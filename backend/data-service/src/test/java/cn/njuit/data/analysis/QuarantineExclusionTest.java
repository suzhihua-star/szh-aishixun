package cn.njuit.data.analysis;

import cn.njuit.data.DataServiceApplication;
import cn.njuit.data.application.analysis.StatService;
import cn.njuit.data.application.analysis.StatSnapshotView;
import cn.njuit.data.application.analysis.StatValue;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 隔离与待补全数据不参与统计（INV-09 / AC-24）。
 *
 * <p>同一技能挂三条招聘需求：正常、企业待补全、需求已关闭；只有正常那条进入统计。</p>
 *
 * <p>实现来源：T069。</p>
 */
@SpringBootTest(classes = DataServiceApplication.class)
@Testcontainers
class QuarantineExclusionTest {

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
    void onlyActivePostingEntersStatisticsAndForecastInput() {
        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertEquals(1, view.getValues().size(), "隔离与关闭的数据都不进入统计");
        StatValue only = view.getValues().get(0);
        assertEquals(1.0d, only.getMetricValue(), "同一技能只计正常那条岗位");
        assertEquals(2, view.getQuarantinedCount(), "口径说明要能报出被排除的隔离/关闭数量");
        assertEquals(1, view.getSourceBatchIds().size(),
                "参与计算的批次只含正常数据所在批次，预测输入快照同源（AC-24）");
        assertTrue(view.getSourceBatchIds().contains(batchOk),
                "隔离数据的批次不得出现在 sourceBatchIds 中");
    }

    private long batchOk;
    private long batchQuarantine;

    private void seed() {
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status) VALUES ('QTEST', '隔离测试来源', 'GOV_STAT', 1, '2024-01-01', 'ACTIVE')");
        long sourceId = jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'QTEST'", Long.class);

        batchOk = insertBatch("Q-OK", sourceId);
        batchQuarantine = insertBatch("Q-BAD", sourceId);

        long enterpriseOk = insertEnterprise(sourceId, "正常企业", "ACTIVE");
        long enterpriseQuarantine = insertEnterprise(sourceId, "待补全企业", "PENDING_COMPLETE");

        long jobOk = insertJob(enterpriseOk, sourceId, "正常岗位");
        long jobQuarantine = insertJob(enterpriseQuarantine, sourceId, "待补全岗位");
        long jobClosed = insertJob(enterpriseOk, sourceId, "已关闭岗位");

        long postingOk = insertPosting(jobOk, sourceId, batchOk, "2024-06-01", "ACTIVE");
        long postingQuarantine = insertPosting(jobQuarantine, sourceId, batchQuarantine, "2024-06-02", "ACTIVE");
        long postingClosed = insertPosting(jobClosed, sourceId, batchQuarantine, "2024-06-03", "CLOSED");

        long skillId = insertSkill("S-ISO", "隔离测试技能", sourceId);
        insertJobSkill(jobOk, skillId, postingOk, "APPROVED", 0.95d);
        insertJobSkill(jobQuarantine, skillId, postingQuarantine, "APPROVED", 0.95d);
        insertJobSkill(jobClosed, skillId, postingClosed, "APPROVED", 0.95d);
    }

    private long insertBatch(String no, long sourceId) {
        jdbc.update("INSERT INTO import_batch (batch_no, source_id, import_mode, total_rows, status, operator_id)"
                + " VALUES (?, ?, 'MANUAL', 1, 'IMPORTED', 1)", no, sourceId);
        return jdbc.queryForObject("SELECT id FROM import_batch WHERE batch_no = ?", Long.class, no);
    }

    private long insertEnterprise(long sourceId, String name, String dataStatus) {
        jdbc.update("INSERT INTO enterprise (enterprise_name, region_province, region_city, source_id,"
                + " imported_at, imported_by, name_norm, data_status)"
                + " VALUES (?, '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, ?, ?)",
                name, sourceId, name, dataStatus);
        return jdbc.queryForObject("SELECT id FROM enterprise WHERE enterprise_name = ?", Long.class, name);
    }

    private long insertJob(long enterpriseId, long sourceId, String name) {
        jdbc.update("INSERT INTO job (enterprise_id, job_name, job_name_norm, region_province, region_city,"
                + " source_id, imported_at, imported_by, data_status)"
                + " VALUES (?, ?, ?, '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                enterpriseId, name, name, sourceId);
        return jdbc.queryForObject("SELECT id FROM job WHERE job_name = ?", Long.class, name);
    }

    private long insertPosting(long jobId, long sourceId, long batchId, String publishDate, String status) {
        jdbc.update("INSERT INTO job_posting (job_id, source_id, batch_id, region_province, region_city,"
                + " dedupe_key, publish_date, publish_year, import_row_no, imported_at, imported_by, status)"
                + " VALUES (?, ?, ?, '江苏省', '南京市', ?, ?, 2024, 1, CURRENT_TIMESTAMP(3), 1, ?)",
                jobId, sourceId, batchId, "iso-" + jobId + "-" + publishDate, publishDate, status);
        return jdbc.queryForObject("SELECT id FROM job_posting WHERE dedupe_key = ?", Long.class,
                "iso-" + jobId + "-" + publishDate);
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
