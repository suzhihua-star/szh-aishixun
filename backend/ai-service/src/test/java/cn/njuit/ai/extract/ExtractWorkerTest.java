package cn.njuit.ai.extract;

import cn.njuit.ai.AiServiceApplication;
import cn.njuit.ai.application.extract.ExtractTaskService;
import cn.njuit.ai.application.extract.ExtractWorker;
import cn.njuit.ai.domain.ai.AiGateway;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Worker 的网关失败策略（RSK-03）：超时/5xx 时任务退回队列且不写任何结果。
 *
 * <p>实现来源：T030。
 */
@SpringBootTest(classes = {AiServiceApplication.class, ExtractWorkerTest.StubGatewayConfig.class})
@Testcontainers
class ExtractWorkerTest {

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
    private ExtractWorker extractWorker;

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
        jdbc.update("DELETE FROM import_batch");
        jdbc.update("DELETE FROM data_source");
        StubGateway.MODE = StubGateway.Mode.SUCCESS;
    }

    @Test
    void successWritesResultAndFinishesTask() {
        long jobId = seedJobWithPosting("熟悉 Java、Spring 与 MySQL");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);

        assertTrue(extractWorker.runOnce());

        assertEquals("SUCCEEDED", jdbc.queryForObject(
                "SELECT status FROM extract_task WHERE id = ?", String.class, taskId));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM extract_result WHERE task_id = ?", Integer.class, taskId));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM job_skill", Integer.class), "结果写入 job_skill 但待复核");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM job_skill WHERE stat_eligible = 1", Integer.class));
    }

    @Test
    void timeoutKeepsTaskQueuedAndWritesNothing() {
        StubGateway.MODE = StubGateway.Mode.TIMEOUT;
        long jobId = seedJobWithPosting("熟悉 Java");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);

        // 已领取并处理过任务（失败也算处理过）：返回 true 让调用方继续领取下一条，
        // 否则队首失败会饿死后续任务；单次失败仍退回 QUEUED 重试。
        assertTrue(extractWorker.runOnce());

        Map<String, Object> task = jdbc.queryForMap(
                "SELECT status, failed_count, error_message FROM extract_task WHERE id = ?", taskId);
        assertEquals("QUEUED", task.get("status"), "网关不可用时任务必须退回队列");
        assertEquals(Integer.valueOf(1), ((Number) task.get("failed_count")).intValue());
        assertNotNull(task.get("error_message"));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM extract_result", Integer.class));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM job_skill", Integer.class),
                "RSK-03：网关不可用时绝不写入低质量数据");
    }

    @Test
    void serverErrorIsTreatedLikeTimeout() {
        StubGateway.MODE = StubGateway.Mode.SERVER_ERROR;
        long jobId = seedJobWithPosting("熟悉 Java");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);

        assertTrue(extractWorker.runOnce());
        assertEquals("QUEUED", jdbc.queryForObject(
                "SELECT status FROM extract_task WHERE id = ?", String.class, taskId));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM job_skill", Integer.class));
    }

    @Test
    void threeGatewayFailuresMarkTaskFailed() {
        StubGateway.MODE = StubGateway.Mode.TIMEOUT;
        long jobId = seedJobWithPosting("熟悉 Java");
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);

        extractWorker.runOnce();
        extractWorker.runOnce();
        extractWorker.runOnce();

        Map<String, Object> task = jdbc.queryForMap(
                "SELECT status, failed_count, error_message FROM extract_task WHERE id = ?", taskId);
        assertEquals("FAILED", task.get("status"), "连续失败 3 次后置 FAILED，避免长期占住队首");
        assertEquals(Integer.valueOf(3), ((Number) task.get("failed_count")).intValue());
        assertNotNull(task.get("error_message"));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM extract_result", Integer.class));
    }

    // ---- helpers ----

    private long seedSource() {
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status) VALUES ('SEED', '种子来源', 'MANUAL', 1, CURRENT_DATE, 'ACTIVE')");
        return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
    }

    /** 候选词命中标准技能库，才能写入 job_skill。 */
    private void seedSkill(long sourceId) {
        jdbc.update("INSERT INTO skill (skill_code, skill_name, skill_type, category_code, source_id,"
                + " imported_at, imported_by, status)"
                + " VALUES ('S-JAVA', 'Java', 'TECH', 'LANG', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                sourceId);
    }

    private long seedJobWithPosting(String description) {
        long sourceId = seedSource();
        seedSkill(sourceId);
        jdbc.update("INSERT INTO import_batch (batch_no, source_id, import_mode, total_rows, success_rows,"
                + " failed_rows, status, operator_id) VALUES ('B-SEED', ?, 'MANUAL', 1, 1, 0, 'IMPORTED', 1)",
                sourceId);
        long batchId = jdbc.queryForObject(
                "SELECT id FROM import_batch WHERE batch_no = 'B-SEED'", Long.class);
        jdbc.update("INSERT INTO enterprise (enterprise_name, region_province, region_city, source_id,"
                + " imported_at, imported_by, name_norm, data_status)"
                + " VALUES ('示例企业', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, '示例企业', 'ACTIVE')",
                sourceId);
        long enterpriseId = jdbc.queryForObject(
                "SELECT id FROM enterprise WHERE enterprise_name = '示例企业'", Long.class);
        jdbc.update("INSERT INTO job (enterprise_id, job_name, job_name_norm, description,"
                + " region_province, region_city, source_id, imported_at, imported_by, data_status)"
                + " VALUES (?, 'Java开发', 'java开发', ?, '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                enterpriseId, description, sourceId);
        long jobId = jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class);
        jdbc.update("INSERT INTO job_posting (job_id, source_id, batch_id, region_province, region_city,"
                + " dedupe_key, publish_year, import_row_no, imported_at, imported_by, status)"
                + " VALUES (?, ?, ?, '江苏省', '南京市', ?, 2024, 1, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                jobId, sourceId, batchId, "dk-" + jobId);
        return jobId;
    }

    /** 进程内 stub：用静态模式驱动成功 / 超时 / 5xx。 */
    @TestConfiguration
    static class StubGatewayConfig {
        @Bean
        @Primary
        AiGateway stubAiGateway() {
            return new StubGateway();
        }
    }

    /** 无状态 stub，模式由测试用例设置。 */
    static class StubGateway implements AiGateway {
        enum Mode {SUCCESS, TIMEOUT, SERVER_ERROR}

        static volatile Mode MODE = Mode.SUCCESS;

        @Override
        public ExtractionResponse extract(ExtractionRequest request) {
            if (MODE == Mode.TIMEOUT) {
                throw new GatewayUnavailableException("stub timeout, traceId=" + request.getTraceId());
            }
            if (MODE == Mode.SERVER_ERROR) {
                throw new GatewayUnavailableException("stub 500, traceId=" + request.getTraceId());
            }
            return new ExtractionResponse(Collections.singletonList(
                    new ExtractedCandidate("Java", "TECH", 0.91)), "stub-v1");
        }
    }
}
