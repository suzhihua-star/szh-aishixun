package cn.njuit.ai.extract;

import cn.njuit.ai.AiServiceApplication;
import cn.njuit.ai.application.extract.ExtractTaskService;
import cn.njuit.ai.application.extract.ReviewService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 抽取任务领取、复核门禁与待复核不计统计的集成测试（AC-08）。
 *
 * <p>实现来源：T028。
 */
@SpringBootTest(classes = AiServiceApplication.class)
@Testcontainers
class ExtractReviewTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("ai_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        // 关闭 Boot 自带的 Flyway，改由 @BeforeEach 手动把 data-service + ai-service 迁移到同一 schema
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("app.db.data-schema", () -> "");
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ExtractTaskService extractTaskService;

    @Autowired
    private ReviewService reviewService;

    @BeforeEach
    void migrateAndClean() {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("filesystem:../data-service/src/main/resources/db/migration",
                        "filesystem:src/main/resources/db/migration")
                .baselineOnMigrate(true)
                .load()
                .migrate();
        jdbc.update("DELETE FROM extract_result");
        jdbc.update("DELETE FROM extract_task");
        jdbc.update("DELETE FROM job_skill");
        jdbc.update("DELETE FROM skill_alias");
        jdbc.update("DELETE FROM skill");
        jdbc.update("DELETE FROM job_posting");
        jdbc.update("DELETE FROM job");
        jdbc.update("DELETE FROM enterprise");
        jdbc.update("DELETE FROM data_source");
    }

    @Test
    void claimIsAtomicSoOnlyOneWorkerGetsTheTask() {
        long jobId = seedJob();
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);

        Long first = extractTaskService.claimNext();
        Long second = extractTaskService.claimNext();

        assertEquals(Long.valueOf(taskId), first, "第一个 Worker 应领到任务");
        assertNull(second, "任务已被领取，第二个 Worker 不应再拿到");
        assertEquals("RUNNING", jdbc.queryForObject(
                "SELECT status FROM extract_task WHERE id = ?", String.class, taskId));
    }

    @Test
    void reviewFlipsStatEligibleAndPendingResultIsExcluded() {
        long jobId = seedJob();
        long skillId = seedSkill("Java");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();

        long resultId = extractTaskService.recordResult(taskId, jobId, null, "熟悉 Java 与 Spring",
                Long.valueOf(skillId), "TECH", Double.valueOf(0.92), "KEY", "extract-v1", 1L);

        assertEquals(Integer.valueOf(0), countEligible(), "AC-08：待复核结果不得进入正式技能统计");
        assertEquals("PENDING", jdbc.queryForObject(
                "SELECT review_status FROM extract_result WHERE id = ?", String.class, resultId));

        reviewService.approve(resultId, 5L);

        assertEquals(Integer.valueOf(1), countEligible(), "复核通过后 stat_eligible 应翻转为 1");
        assertEquals("APPROVED", jdbc.queryForObject(
                "SELECT review_status FROM extract_result WHERE id = ?", String.class, resultId));
        assertEquals(Integer.valueOf(5), jdbc.queryForObject(
                "SELECT reviewed_by FROM extract_result WHERE id = ?", Integer.class, resultId));
    }

    @Test
    void lowRiskHighConfidenceIsAutoApprovedAndCounted() {
        long jobId = seedJob();
        long skillId = seedSkill("Git");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();

        long resultId = extractTaskService.recordResult(taskId, jobId, null, "使用 Git 协作",
                Long.valueOf(skillId), "TOOL", Double.valueOf(0.95), "LOW", "extract-v1", 1L);

        assertEquals("AUTO_APPROVED", jdbc.queryForObject(
                "SELECT review_status FROM extract_result WHERE id = ?", String.class, resultId),
                "INV-04：低风险字段达到阈值可自动生效");
        assertEquals(Integer.valueOf(1), countEligible());
    }

    @Test
    void lowConfidenceKeyFieldStaysPending() {
        long jobId = seedJob();
        long skillId = seedSkill("微服务");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();

        long resultId = extractTaskService.recordResult(taskId, jobId, null, "微服务经验",
                Long.valueOf(skillId), "ENGINEERING", Double.valueOf(0.55), "KEY", "extract-v1", 1L);

        assertEquals("PENDING", jdbc.queryForObject(
                "SELECT review_status FROM extract_result WHERE id = ?", String.class, resultId));
        assertEquals(Integer.valueOf(0), countEligible());
    }

    @Test
    void reviewRejectsUnknownOrAlreadyDecidedResults() {
        assertThrows(IllegalArgumentException.class, () -> reviewService.approve(999999L, 5L));

        long jobId = seedJob();
        long skillId = seedSkill("SQL");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();
        long resultId = extractTaskService.recordResult(taskId, jobId, null, "熟练 SQL",
                Long.valueOf(skillId), "TECH", Double.valueOf(0.9), "KEY", "extract-v1", 1L);

        reviewService.approve(resultId, 5L);
        assertThrows(IllegalArgumentException.class, () -> reviewService.approve(resultId, 6L),
                "已复核结果不得重复复核");
        assertTrue(countEligible() >= 1);
    }

    @Test
    void staleJobResultGetsBusinessErrorInsteadOfForeignKeyFailure() {
        long jobId = seedJob();
        long skillId = seedSkill("Vue");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();
        long resultId = extractTaskService.recordResult(taskId, jobId, null, "熟悉 Vue",
                Long.valueOf(skillId), "TECH", Double.valueOf(0.9), "KEY", "extract-v1", 1L);

        // 模拟岗位数据重导：把结果指向一个已不存在的 job_id，直接插 job_skill 会触发外键异常。
        jdbc.update("UPDATE extract_result SET job_id = 999999999 WHERE id = ?", resultId);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> reviewService.approve(resultId, 5L));
        assertTrue(error.getMessage().contains("岗位数据已更新"), "应给出可操作的业务提示");
        assertEquals("PENDING", jdbc.queryForObject(
                "SELECT review_status FROM extract_result WHERE id = ?", String.class, resultId),
                "失败时不得留下半复核状态");

        reviewService.reject(resultId, 5L, "岗位已失效");
        assertEquals("REJECTED", jdbc.queryForObject(
                "SELECT review_status FROM extract_result WHERE id = ?", String.class, resultId));
    }

    // ---- helpers ----

    private Integer countEligible() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM job_skill WHERE stat_eligible = 1", Integer.class);
    }

    private long seedSource() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM data_source WHERE source_code = 'SEED'",
                Integer.class);
        if (count != null && count.intValue() > 0) {
            return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
        }
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status) VALUES ('SEED', '种子来源', 'MANUAL', 1, CURRENT_DATE, 'ACTIVE')");
        return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
    }

    private long seedJob() {
        long sourceId = seedSource();
        jdbc.update("INSERT INTO enterprise (enterprise_name, region_province, region_city, source_id,"
                + " imported_at, imported_by, name_norm, data_status)"
                + " VALUES ('示例企业', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, '示例企业', 'ACTIVE')",
                sourceId);
        long enterpriseId = jdbc.queryForObject(
                "SELECT id FROM enterprise WHERE enterprise_name = '示例企业'", Long.class);
        jdbc.update("INSERT INTO job (enterprise_id, job_name, job_name_norm, region_province, region_city,"
                + " source_id, imported_at, imported_by, data_status)"
                + " VALUES (?, 'Java开发', 'java开发', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                enterpriseId, sourceId);
        return jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class);
    }

    private long seedSkill(String name) {
        long sourceId = seedSource();
        jdbc.update("INSERT INTO skill (skill_code, skill_name, skill_type, category_code, status,"
                        + " source_id, imported_at, imported_by, version_no)"
                        + " VALUES (?, ?, 'TECH', 'LANG', 'ACTIVE', ?, CURRENT_TIMESTAMP(3), 1, 1)",
                "S-" + name, name, sourceId);
        return jdbc.queryForObject("SELECT id FROM skill WHERE skill_name = ?", Long.class, name);
    }
}
