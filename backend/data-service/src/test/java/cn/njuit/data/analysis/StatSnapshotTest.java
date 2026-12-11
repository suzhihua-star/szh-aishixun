package cn.njuit.data.analysis;

import cn.njuit.data.DataServiceApplication;
import cn.njuit.data.application.analysis.StatService;
import cn.njuit.data.application.analysis.StatSnapshotSummary;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        assertEquals(3, view.getValues().size(), "只统计 APPROVED/AUTO_APPROVED 的技能要求（INV-04），并按月展开");
        long pythonId = jdbc.queryForObject("SELECT id FROM skill WHERE skill_code = 'S-PY'", Long.class);
        for (StatValue value : view.getValues()) {
            assertTrue(value.getEntityId().longValue() != pythonId, "只有 PENDING 的技能不得进入统计");
        }
        assertTrue(view.getValues().get(0).getMetricValue() >= view.getValues().get(1).getMetricValue(),
                "结果按热度降序并带排名");
        assertEquals(Integer.valueOf(1), view.getValues().get(0).getRankNo());
        assertEquals("Java", view.getValues().get(0).getEntityName(),
                "趋势图要显示技能名，而不是只给 entity_id");
    }

    @Test
    void aggregatesSkillByPublishMonth() {
        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);
        long javaId = jdbc.queryForObject("SELECT id FROM skill WHERE skill_code = 'S-JAVA'", Long.class);

        List<String> periods = new ArrayList<String>();
        for (StatValue value : view.getValues()) {
            if (value.getEntityId().longValue() == javaId) {
                periods.add(value.getPeriod());
                assertEquals(1.0d, value.getMetricValue(), 0.0001d, "每月按去重岗位计数");
            }
        }
        assertEquals(Arrays.asList("2024-05-01", "2024-06-01"), periods,
                "同一技能跨月出现时必须写多条 period，而不是都落在窗口末日");
    }

    @Test
    void supportsSkillTrendMetric() {
        StatSnapshotView view = statService.build("SKILL_TREND", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertEquals("SKILL_TREND", view.getMetricCode());
        assertEquals("READY", view.getStatus());
        assertEquals(3, view.getValues().size(), "趋势口径与热度共用同一套月度结果");
    }

    @Test
    void postingTrendCountsActivePostingsWithoutReviewedSkills() {
        StatSnapshotView view = statService.build("POSTING_TREND", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertEquals("POSTING_TREND", view.getMetricCode());
        assertEquals("READY", view.getStatus());
        assertEquals(2, view.getValues().size(), "5 月 1 条、6 月 3 条 ACTIVE 招聘需求");
        StatValue may = view.getValues().get(0);
        assertEquals("2024-05-01", may.getPeriod());
        assertEquals(1.0d, may.getMetricValue(), 0.0001d);
        assertEquals("REGION", may.getEntityType());
        assertEquals(Long.valueOf(0L), may.getEntityId());
        assertEquals("南京市", may.getRegionCode());
        assertEquals(Integer.valueOf(1), may.getRankNo());
        StatValue june = view.getValues().get(1);
        assertEquals("2024-06-01", june.getPeriod());
        assertEquals(3.0d, june.getMetricValue(), 0.0001d,
                "posting4 没有已复核技能，招聘需求口径仍必须计入");
        assertEquals(2, view.getSourceBatchIds().size(), "参与计算的批次必须落快照");
        assertEquals(Integer.valueOf(1), view.getQuarantinedCount(), "POSTING_TREND 用招聘需求的隔离计数");
    }

    @Test
    void postingTrendWithoutCityAggregatesWholeProvince() {
        StatSnapshotView view = statService.build("POSTING_TREND", "江苏省", "", windowStart, windowEnd, 1L);

        assertEquals(2, view.getValues().size(), "省级汇总仍应包含南京市的招聘需求");
        assertEquals("江苏省", view.getValues().get(0).getRegionCode(), "无市级时结果挂到省级");
        assertEquals(1.0d, view.getValues().get(0).getMetricValue(), 0.0001d);
    }

    @Test
    void postingTrendExcludesClosedPosting() {
        StatSnapshotView view = statService.build("POSTING_TREND", "江苏省", "南京市",
                LocalDate.of(2024, 5, 1), LocalDate.of(2024, 7, 31), 1L);

        assertEquals(2, view.getValues().size(), "CLOSED 招聘需求不得进入趋势");
        for (StatValue value : view.getValues()) {
            assertNotEquals("2024-07-01", value.getPeriod());
        }
    }

    @Test
    void postingTrendDefaultWindowIgnoresClosedPosting() {
        StatSnapshotView view = statService.build("POSTING_TREND", "江苏省", "南京市", null, null, 1L);

        assertEquals("2024-06-20", view.getWindowEnd(), "默认窗口只取 ACTIVE 招聘需求的发布日期");
        assertEquals(2, view.getValues().size());
    }

    @Test
    void matchesProvinceAndCityWithOrWithoutSuffix() {
        long jobId = jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class);
        long sourceId = jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
        long batchId = jdbc.queryForObject("SELECT id FROM import_batch WHERE batch_no = 'B1'", Long.class);
        long postingId = insertPosting(jobId, sourceId, batchId, "2024-08-01");
        jdbc.update("UPDATE job_posting SET region_province = '江苏', region_city = '南京' WHERE id = ?", postingId);

        StatSnapshotView view = statService.build("POSTING_TREND", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertEquals(3, view.getValues().size(), "带后缀与不带后缀的省份/城市必须都能匹配");
        assertEquals("2024-08-01", view.getValues().get(2).getPeriod());
        assertEquals(1.0d, view.getValues().get(2).getMetricValue(), 0.0001d);
    }

    @Test
    void supersedesOldCaliberSnapshotOnRebuild() {
        jdbc.update("INSERT INTO stat_snapshot (snapshot_no, metric_code, scope, window_start, window_end,"
                        + " caliber_note, source_batch_ids, status, built_at)"
                        + " VALUES ('STAT-OLD', 'SKILL_HEAT', CAST(? AS JSON), '2024-01-01', '2024-12-31',"
                        + " 'CALIBER-1|旧口径', CAST('[]' AS JSON), 'READY', CURRENT_TIMESTAMP(3))",
                "{\"province\":\"江苏省\",\"city\":\"南京市\"}");
        long oldId = jdbc.queryForObject("SELECT id FROM stat_snapshot WHERE snapshot_no = 'STAT-OLD'", Long.class);

        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);

        assertNotEquals(Long.valueOf(oldId), view.getId(), "口径变化后不得复用旧口径快照");
        assertEquals("SUPERSEDED", jdbc.queryForObject(
                "SELECT status FROM stat_snapshot WHERE id = ?", String.class, oldId),
                "旧口径快照必须保留下标记为 SUPERSEDED（REQ-06）");
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM stat_snapshot WHERE status = 'READY'", Integer.class));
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

    @Test
    void supportsJobHeatMetric() {
        StatSnapshotView view = statService.build("JOB_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);
        long javaJobId = jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class);
        long vueJobId = jdbc.queryForObject("SELECT id FROM job WHERE job_name = '前端开发'", Long.class);

        assertEquals("JOB_HEAT", view.getMetricCode());
        assertEquals("READY", view.getStatus());
        assertEquals(3, view.getValues().size(), "5 月 Java 1 条；6 月 Java 2 条、前端 1 条");
        StatValue may = view.getValues().get(0);
        assertEquals("2024-05-01", may.getPeriod());
        assertEquals("JOB", may.getEntityType());
        assertEquals(Long.valueOf(javaJobId), may.getEntityId());
        assertEquals("Java开发", may.getEntityName(), "岗位热度同样应返回可读岗位名");
        assertEquals(1.0d, may.getMetricValue(), 0.0001d);
        assertEquals(Integer.valueOf(1), may.getRankNo());
        StatValue juneJava = view.getValues().get(1);
        assertEquals("2024-06-01", juneJava.getPeriod());
        assertEquals(Long.valueOf(javaJobId), juneJava.getEntityId());
        assertEquals(2.0d, juneJava.getMetricValue(), 0.0001d, "同岗位同月两条 ACTIVE 需求");
        assertEquals(Integer.valueOf(1), juneJava.getRankNo(), "排名按同一周期内重新计算");
        StatValue juneVue = view.getValues().get(2);
        assertEquals(Long.valueOf(vueJobId), juneVue.getEntityId());
        assertEquals(1.0d, juneVue.getMetricValue(), 0.0001d);
        assertEquals(Integer.valueOf(2), juneVue.getRankNo());
        assertEquals(Integer.valueOf(1), view.getQuarantinedCount(), "CLOSED 招聘需求被排除");
        for (StatValue value : view.getValues()) {
            assertNotEquals("2024-07-01", value.getPeriod(), "CLOSED 招聘需求不得进入岗位热度");
        }
    }

    @Test
    void listsAndDeletesSnapshotLogically() {
        StatSnapshotView view = statService.build("SKILL_HEAT", "江苏省", "南京市", windowStart, windowEnd, 1L);
        List<StatSnapshotSummary> before = statService.list();
        assertEquals(1, before.size());
        assertEquals(view.getId(), before.get(0).getId(), "列表直接给出可加载的快照 ID");
        assertEquals("南京市", before.get(0).getCity());

        statService.delete(view.getId());
        assertTrue(statService.list().isEmpty(), "删除后列表不应包含已删除快照");
        assertEquals("DELETED", jdbc.queryForObject(
                "SELECT status FROM stat_snapshot WHERE id = ?", String.class, view.getId()));
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM stat_result WHERE snapshot_id = ?",
                Integer.class, view.getId()).intValue() > 0, "逻辑删除必须保留结果行（INV-06）");
        assertThrows(IllegalArgumentException.class, () -> statService.load(view.getId()),
                "已删除快照不能再按 ID 加载");

        StatSnapshotView rebuilt = statService.build("SKILL_HEAT", "江苏省", "南京市",
                windowStart, windowEnd, 1L);
        assertNotEquals(view.getId(), rebuilt.getId(), "删除后的同口径请求应生成新快照，而不是复用 DELETED");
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
        long posting3 = insertPosting(job1, sourceId, batch1, "2024-06-15");
        insertPosting(job1, sourceId, batch1, "2024-06-20");
        insertPosting(job2, sourceId, batch2, "2024-07-01", "CLOSED");

        long javaId = insertSkill("S-JAVA", "Java", sourceId);
        long vueId = insertSkill("S-VUE", "Vue", sourceId);
        long pythonId = insertSkill("S-PY", "Python", sourceId);
        insertJobSkill(job1, javaId, posting1, "APPROVED", 0.95);
        insertJobSkill(job2, vueId, posting2, "APPROVED", 0.90);
        // 同一技能在 6 月再次出现：必须生成第二条 period=2024-06-01，而不是覆盖 5 月（REQ-06）。
        insertJobSkill(job1, javaId, posting3, "APPROVED", 0.95);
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
        return insertPosting(jobId, sourceId, batchId, publishDate, "ACTIVE");
    }

    private long insertPosting(long jobId, long sourceId, long batchId, String publishDate, String status) {
        jdbc.update("INSERT INTO job_posting (job_id, source_id, batch_id, region_province, region_city,"
                + " dedupe_key, publish_date, publish_year, import_row_no, imported_at, imported_by, status)"
                + " VALUES (?, ?, ?, '江苏省', '南京市', ?, ?, 2024, 1, CURRENT_TIMESTAMP(3), 1, ?)",
                jobId, sourceId, batchId, "dk-" + jobId + "-" + batchId + "-" + publishDate, publishDate, status);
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
