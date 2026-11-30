package cn.njuit.data.analysis;

import cn.njuit.data.DataServiceApplication;
import cn.njuit.data.application.analysis.StatService;
import cn.njuit.data.application.analysis.StatSnapshotView;
import cn.njuit.data.application.analysis.StatValue;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统计快照：只统计可统计的技能要求、同口径幂等、数值可回溯批次。
 *
 * <p>实现来源：T031。
 */
@SpringBootTest(classes = DataServiceApplication.class)
@Testcontainers
class StatSnapshotTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("data_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StatService statService;

    @Autowired
    private ObjectMapper objectMapper;

    private final LocalDate windowStart = LocalDate.of(2024, 1, 1);
    private final LocalDate windowEnd = LocalDate.of(2024, 12, 31);

    @BeforeEach
    void cleanAndSeed() {
        jdbc.update("DELETE FROM stat_result");
        jdbc.update("DELETE FROM stat_snapshot");
        jdbc.update("DELETE FROM job_skill");
        jdbc.update("DELETE FROM job_posting");
        jdbc.update("DELETE FROM job");
        jdbc.update("DELETE FROM enterprise");
        jdbc.update("DELETE FROM import_batch");
        jdbc.update("DELETE FROM skill");
        jdbc.update("DELETE FROM data_source");
        seed();
    }

    @Test
    void buildsSnapshotFromEligibleRowsOnly() {
        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertEquals("READY", view.getStatus());
        assertEquals(2, view.getValues().size(), "只统计 APPROVED/AUTO_APPROVED 的技能要求（INV-04）");
        long pythonId = jdbc.queryForObject("SELECT id FROM skill WHERE skill_code = 'S-PY'", Long.class);
        for (StatValue value : view.getValues()) {
            assertTrue(value.getEntityId().longValue() != pythonId, "只有 PENDING 的技能不得进入统计");
        }
        assertTrue(view.getValues().get(0).getMetricValue() >= view.getValues().get(1).getMetricValue(),
                "结果按热度降序并带排名");
        assertEquals(Integer.valueOf(1), view.getValues().get(0).getRankNo());
    }

    @Test
    void repeatedSameCaliberHitsExistingSnapshot() {
        StatSnapshotView first = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);
        StatSnapshotView second = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertEquals(first.getId(), second.getId(), "同口径重复请求必须命中既有快照");
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM stat_snapshot", Integer.class));
    }

    @Test
    void snapshotIsTraceableToSourceBatches() throws Exception {
        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);

        String raw = jdbc.queryForObject(
                "SELECT source_batch_ids FROM stat_snapshot WHERE id = ?", String.class, view.getId());
        JsonNode batches = objectMapper.readTree(raw);
        assertNotNull(batches);
        assertEquals(2, batches.size(), "参与计算的批次集合必须落快照");
        assertTrue(batches.get(0).asLong() > 0 && batches.get(1).asLong() > 0,
                "批次 id 必须是真实导入批次");
        assertTrue(view.getValues().get(0).getMetricValue() > 0);
    }

    @Test
    void ignoresRowsOutsideWindow() {
        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市",
                LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31), 1L);
        assertTrue(view.getValues().isEmpty(), "窗口外数据不参与统计");
    }

    // ---- seed ----

    private void seed() {
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status) VALUES ('SEED', '种子来源', 'MANUAL', 1, CURRENT_DATE, 'ACTIVE')");
        long sourceId = jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
        insertBatch("B1", sourceId);
        insertBatch("B2", sourceId);
        long batch1 = jdbc.queryForObject("SELECT id FROM import_batch WHERE batch_no = 'B1'", Long.class);
        long batch2 = jdbc.queryForObject("SELECT id FROM import_batch WHERE batch_no = 'B2'", Long.class);

        long enterpriseId = insertEnterprise(sourceId, "企业甲");
        long job1 = insertJob(enterpriseId, sourceId, "Java开发");
        long job2 = insertJob(enterpriseId, sourceId, "前端开发");
        long posting1 = insertPosting(job1, sourceId, batch1, "2024-05-01");
        long posting2 = insertPosting(job2, sourceId, batch2, "2024-06-01");

        long javaId = insertSkill("S-JAVA", "Java", sourceId);
        long vueId = insertSkill("S-VUE", "Vue", sourceId);
        long pythonId = insertSkill("S-PY", "Python", sourceId);
        insertJobSkill(job1, javaId, posting1, "APPROVED", 0.95);
        insertJobSkill(job2, vueId, posting2, "APPROVED", 0.90);
        // 只有 PENDING 行的技能必须被统计口径排除（INV-04）
        insertJobSkill(job1, pythonId, posting1, "PENDING", 0.55);
    }

    private void insertBatch(String no, long sourceId) {
        jdbc.update("INSERT INTO import_batch (batch_no, source_id, import_mode, total_rows, status, operator_id)"
                + " VALUES (?, ?, 'MANUAL', 1, 'IMPORTED', 1)", no, sourceId);
    }

    private long insertEnterprise(long sourceId, String name) {
        jdbc.update("INSERT INTO enterprise (enterprise_name, region_province, region_city, source_id,"
                + " imported_at, imported_by, name_norm, data_status)"
                + " VALUES (?, '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, ?, 'ACTIVE')", name, sourceId, name);
        return jdbc.queryForObject("SELECT id FROM enterprise WHERE enterprise_name = ?", Long.class, name);
    }

    private long insertJob(long enterpriseId, long sourceId, String name) {
        jdbc.update("INSERT INTO job (enterprise_id, job_name, job_name_norm, region_province, region_city,"
                + " source_id, imported_at, imported_by, data_status)"
                + " VALUES (?, ?, ?, '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                enterpriseId, name, name, sourceId);
        return jdbc.queryForObject("SELECT id FROM job WHERE job_name = ?", Long.class, name);
    }

    private long insertPosting(long jobId, long sourceId, long batchId, String publishDate) {
        jdbc.update("INSERT INTO job_posting (job_id, source_id, batch_id, region_province, region_city,"
                + " dedupe_key, publish_date, publish_year, import_row_no, imported_at, imported_by, status)"
                + " VALUES (?, ?, ?, '江苏省', '南京市', ?, ?, 2024, 1, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                jobId, sourceId, batchId, "dk-" + jobId + "-" + batchId + "-" + publishDate, publishDate);
        return jdbc.queryForObject("SELECT id FROM job_posting WHERE job_id = ? ORDER BY id DESC LIMIT 1",
                Long.class, jobId);
    }

    private long insertSkill(String code, String name, long sourceId) {
        jdbc.update("INSERT INTO skill (skill_code, skill_name, skill_type, category_code, source_id,"
                + " imported_at, imported_by, status)"
                + " VALUES (?, ?, 'TECH', 'LANG', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')", code, name, sourceId);
        return jdbc.queryForObject("SELECT id FROM skill WHERE skill_code = ?", Long.class, code);
    }

    private void insertJobSkill(long jobId, long skillId, long postingId, String reviewStatus, double confidence) {
        jdbc.update("INSERT INTO job_skill (job_id, skill_id, posting_id, extract_source, confidence,"
                + " field_risk, review_status, model_version)"
                + " VALUES (?, ?, ?, 'AI', ?, 'KEY', ?, 'stub-v1')",
                jobId, skillId, postingId, confidence, reviewStatus);
    }
}
