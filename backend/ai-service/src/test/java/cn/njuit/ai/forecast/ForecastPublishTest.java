package cn.njuit.ai.forecast;

import cn.njuit.ai.AiServiceApplication;
import cn.njuit.ai.application.forecast.ForecastCandidateView;
import cn.njuit.ai.application.forecast.ForecastModelView;
import cn.njuit.ai.application.forecast.ForecastPublishView;
import cn.njuit.ai.application.forecast.ForecastService;
import cn.njuit.ai.application.forecast.ForecastSnapshotSummary;
import cn.njuit.ai.application.forecast.MimoForecastClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 预测发布、复算与预警（AC-13/15/16）。
 *
 * <p>实现来源：T033。
 */
@SpringBootTest(classes = AiServiceApplication.class)
@Testcontainers
class ForecastPublishTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");
    private static final String REGION = "南京市";

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("forecast_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("app.db.data-schema", MYSQL::getDatabaseName);
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ForecastService forecastService;

    @MockBean
    private MimoForecastClient mimoForecastClient;

    @BeforeEach
    void migrateAndClean() {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("filesystem:../data-service/src/main/resources/db/migration",
                        "filesystem:src/main/resources/db/migration")
                .baselineOnMigrate(true)
                .load()
                .migrate();
        jdbc.update("DELETE FROM alert");
        jdbc.update("DELETE FROM forecast_eval");
        jdbc.update("DELETE FROM forecast_result");
        jdbc.update("DELETE FROM forecast_input_series");
        jdbc.update("DELETE FROM forecast_snapshot");
        jdbc.update("DELETE FROM forecast_model");
        jdbc.update("DELETE FROM stat_result");
        jdbc.update("DELETE FROM stat_snapshot");

        jdbc.update("INSERT INTO forecast_model (model_code, model_name, version, algorithm, status, created_by,"
                + " note) VALUES ('LINEAR', '线性趋势基线', 'v1', 'OLS', 'ACTIVE', 1, '样本≥30 期可用')");
        jdbc.update("INSERT INTO forecast_model (model_code, model_name, version, algorithm, status, created_by,"
                + " note) VALUES ('MIMO', 'MiMo 大模型分析', 'v1', 'MIMO', 'ACTIVE', 1, '样本≥12 期可用')");
        jdbc.update("INSERT INTO forecast_model (model_code, model_name, version, algorithm, status, created_by,"
                + " note) VALUES ('HOLT', 'Holt 阻尼趋势', 'v1', 'HOLT', 'ACTIVE', 1, '样本≥30 期可用')");
        jdbc.update("INSERT INTO forecast_model (model_code, model_name, version, algorithm, status, created_by,"
                + " note) VALUES ('AUTO', '回测自动选型', 'v1', 'AUTO', 'ACTIVE', 1, '按回测 MAPE 选择 LOCAL 模型')");
        seedHistory(7L, 36);
        seedHistory(8L, 5);
    }

    @Test
    void publishBindsModelAndSnapshot() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), null);

        assertEquals("PUBLISHED", view.getStatus());
        assertEquals(Long.valueOf(0), jdbc.queryForObject(
                "SELECT created_by FROM forecast_snapshot WHERE id = ?", Long.class, view.getSnapshotId()),
                "未传操作人时必须回落系统账号 0，而不是 500");
        assertEquals("LINEAR/v1", view.getModelVersion());
        assertEquals(36, view.getRowCount(), "输入序列必须落物理副本");
        assertEquals(Integer.valueOf(36), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_input_series WHERE snapshot_id = ?", Integer.class,
                view.getSnapshotId()));
        assertEquals(Integer.valueOf(36), jdbc.queryForObject(
                "SELECT row_count FROM forecast_snapshot WHERE id = ?", Integer.class, view.getSnapshotId()));
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_result WHERE snapshot_id = ? AND status = 'PUBLISHED'",
                Integer.class, view.getSnapshotId()));
        assertNotNull(jdbc.queryForObject(
                "SELECT published_at FROM forecast_result WHERE snapshot_id = ? LIMIT 1", Object.class,
                view.getSnapshotId()));
    }

    @Test
    void snapshotListExposesPublishedSnapshotForSelection() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));

        List<ForecastSnapshotSummary> snapshots = forecastService.snapshots();
        ForecastSnapshotSummary selected = snapshots.stream()
                .filter((item) -> view.getSnapshotId().equals(item.getSnapshotId()))
                .findFirst().orElse(null);

        assertNotNull(selected, "列表必须包含刚发布的快照");
        assertEquals("LINEAR", selected.getModelCode());
        assertEquals("v1", selected.getModelVersion());
        assertEquals("BUILT", selected.getStatus());
        assertEquals(Integer.valueOf(36), selected.getRowCount());
    }

    @Test
    void snapshotManagementRenamesFiltersAndDeletesLogically() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));
        Long snapshotId = view.getSnapshotId();

        ForecastSnapshotSummary renamed = forecastService.rename(snapshotId, "  2027 基线  ");
        assertEquals("2027 基线", renamed.getLabel(), "备注名必须去掉首尾空白");
        assertEquals(1, forecastService.snapshots("SKILL", "BUILT", "2027", 50).size(),
                "管理列表必须能按维度/状态/关键词筛选");
        assertEquals(0, forecastService.snapshots("REGION", "BUILT", null, 50).size());

        forecastService.delete(snapshotId, Long.valueOf(9));

        assertEquals("DELETED", jdbc.queryForObject(
                "SELECT status FROM forecast_snapshot WHERE id = ?", String.class, snapshotId));
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_result WHERE snapshot_id = ? AND status = 'INVALID'",
                Integer.class, snapshotId));
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_result WHERE snapshot_id = ?", Integer.class, snapshotId),
                "结果行保留，逻辑删除不物理丢弃（INV-06）");
        assertThrows(NoSuchElementException.class, () -> forecastService.load(snapshotId),
                "已删除快照不能再被加载");
        assertThrows(IllegalArgumentException.class, () -> forecastService.delete(snapshotId, Long.valueOf(9)),
                "重复删除必须拒绝");
        assertThrows(IllegalArgumentException.class, () -> forecastService.rename(snapshotId, "复活"),
                "已删除快照不能再改名");
        assertTrue(forecastService.snapshots("SKILL", "DELETED", null, 50).stream()
                        .anyMatch((item) -> snapshotId.equals(item.getSnapshotId())),
                "DELETED 快照仍保留在管理列表，便于追溯");
    }

    @Test
    void deleteClosesAlertsOfDeletedSnapshot() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));
        Long resultId = ((Number) view.getResults().get(0).get("id")).longValue();
        assertEquals("OPEN", jdbc.queryForObject(
                "SELECT status FROM alert WHERE forecast_result_id = ?", String.class, resultId));

        forecastService.delete(view.getSnapshotId(), Long.valueOf(9));

        Map<String, Object> alert = jdbc.queryForMap(
                "SELECT status, close_reason FROM alert WHERE forecast_result_id = ?", resultId);
        assertEquals("CLOSED", alert.get("status"), "删除快照必须关闭其未处理预警");
        assertEquals("快照已删除", alert.get("close_reason"));
    }

    @Test
    void recalcMatchesPublishedWithinInterval() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));

        Map<String, Object> summary = forecastService.recalc(view.getSnapshotId(), Long.valueOf(1));

        assertEquals(Integer.valueOf(2), summary.get("resultCount"));
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT value, lower_bound, upper_bound, recompute_value, recompute_diff"
                        + " FROM forecast_result WHERE snapshot_id = ?", view.getSnapshotId())) {
            double value = ((Number) row.get("value")).doubleValue();
            double lower = ((Number) row.get("lower_bound")).doubleValue();
            double upper = ((Number) row.get("upper_bound")).doubleValue();
            double recompute = ((Number) row.get("recompute_value")).doubleValue();
            assertTrue(lower <= value && value <= upper, "点估计必须落在区间内");
            assertTrue(recompute >= lower - 1e-6 && recompute <= upper + 1e-6,
                    "复算值必须在发布区间内（AC-16）");
        }
    }

    @Test
    void alertCarriesFourElements() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));
        Long resultId = ((Number) view.getResults().get(0).get("id")).longValue();

        Map<String, Object> alert = jdbc.queryForMap(
                "SELECT alert_type, entity_type, entity_id, direction, magnitude, threshold_json, basis"
                        + " FROM alert WHERE forecast_result_id = ?", resultId);
        assertEquals("SKILL", alert.get("entity_type"));
        assertNotNull(alert.get("direction"));
        assertTrue(((Number) alert.get("magnitude")).doubleValue() >= 0);
        assertTrue(String.valueOf(alert.get("threshold_json")).contains("rate"));
        assertTrue(String.valueOf(alert.get("basis")).contains("结果 id="));
    }

    @Test
    void insufficientSampleRefusesPublish() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                forecastService.publish("SKILL", Long.valueOf(8), REGION, 2, "LINEAR", "v1",
                        LocalDate.of(2023, 12, 31), Long.valueOf(1)));
        assertTrue(ex.getMessage().contains("INSUFFICIENT_SAMPLE"));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_snapshot WHERE snapshot_hash IS NOT NULL", Integer.class),
                "样本不足不得留下已发布快照");
    }

    @Test
    void modelCatalogShowsAvailability() {
        when(mimoForecastClient.available()).thenReturn(false);

        List<ForecastModelView> models = forecastService.models();

        assertEquals(4, models.size());
        ForecastModelView linear = models.stream().filter((m) -> "LINEAR".equals(m.getModelCode()))
                .findFirst().orElse(null);
        ForecastModelView mimo = models.stream().filter((m) -> "MIMO".equals(m.getModelCode()))
                .findFirst().orElse(null);
        assertNotNull(linear);
        assertEquals(Integer.valueOf(30), linear.getMinSample());
        assertTrue(linear.isAvailable());
        assertNotNull(mimo);
        assertEquals(Integer.valueOf(12), mimo.getMinSample());
        assertTrue(!mimo.isAvailable());
        assertTrue(mimo.getUnavailableReason().contains("MIMO_API_KEY"));
        assertTrue(models.stream().anyMatch((m) -> "AUTO".equals(m.getModelCode()) && m.isAvailable()),
                "AUTO 必须出现在模型目录中");
    }

    @Test
    void mimoPublishStoresAnalysisAndIntervals() {
        when(mimoForecastClient.available()).thenReturn(true);
        when(mimoForecastClient.forecast(any(MimoForecastClient.Request.class))).thenReturn(
                new MimoForecastClient.Result(
                        Arrays.asList(new MimoForecastClient.Point(2024, 60, 50, 70),
                                new MimoForecastClient.Point(2025, 66, 55, 77)),
                        "需求持续上升，建议关注技能供给。", "MiMo 结构化预测", "mimo-v2.6-flash"));

        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "MIMO", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));

        assertEquals("MIMO/v1", view.getModelVersion());
        assertEquals("MiMo 大模型分析", view.getModelName());
        assertEquals("需求持续上升，建议关注技能供给。", view.getAnalysis());
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_result WHERE snapshot_id = ?", Integer.class, view.getSnapshotId()));
        assertEquals("需求持续上升，建议关注技能供给。", jdbc.queryForObject(
                "SELECT analysis_note FROM forecast_snapshot WHERE id = ?", String.class, view.getSnapshotId()));
        ForecastPublishView loaded = forecastService.load(view.getSnapshotId());
        assertEquals("MIMO/v1", loaded.getModelVersion());
        assertTrue(loaded.getAnalysis().contains("需求持续上升"));
    }

    @Test
    void regionPublishUsesRegionSeries() {
        seedHistory("REGION", 0L, 30);

        ForecastPublishView view = forecastService.publish("REGION", Long.valueOf(0), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(0));

        assertEquals("PUBLISHED", view.getStatus());
        assertEquals(30, view.getRowCount());
        assertEquals("REGION", jdbc.queryForObject(
                "SELECT entity_type FROM forecast_input_series WHERE snapshot_id = ? LIMIT 1", String.class,
                view.getSnapshotId()));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT entity_id FROM forecast_result WHERE snapshot_id = ? LIMIT 1", Integer.class,
                view.getSnapshotId()));
    }

    @Test
    void batchPublishRanksEntitiesAndPersistsEvaluation() {
        seedRegionSeries("南京市", 30);
        seedRegionSeries("苏州市", 30);

        ForecastPublishView view = forecastService.publishBatch("REGION", null, 1, "AUTO", "v1",
                Integer.valueOf(10), 0.20, LocalDate.of(2023, 12, 31), Long.valueOf(0));

        assertEquals("PUBLISHED", view.getStatus());
        assertEquals(2, view.getRanking().size(), "两个区域都必须进入排行");
        assertEquals(Integer.valueOf(1), view.getRanking().get(0).getRank());
        assertTrue(view.getRanking().get(0).getForecastValue()
                >= view.getRanking().get(1).getForecastValue(), "排行必须按预测值降序");
        assertNotNull(view.getEvaluation(), "批量预测必须留下回测评估（AC-13/REQ-09）");
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_eval WHERE snapshot_id = ?", Integer.class, view.getSnapshotId()));
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(DISTINCT region_code) FROM forecast_result WHERE snapshot_id = ?",
                Integer.class, view.getSnapshotId()));
        assertFalse(view.getAdvice().isEmpty(), "批量预测必须给出面向决策者的建议");
        assertTrue(view.getAdvice().get(0).getContent().contains("年需求"),
                "建议要能直接读懂预测值与方向");
        assertTrue(view.getAdvice().get(0).getBasis().contains("快照 #"),
                "建议必须能回溯到快照（INV-05）");
    }

    @Test
    void mimoBatchPublishesModelAnalysisWithoutEvaluation() {
        seedRegionSeries("南京市", 30);
        seedRegionSeries("苏州市", 30);
        when(mimoForecastClient.available()).thenReturn(true);
        when(mimoForecastClient.forecast(any(MimoForecastClient.Request.class))).thenReturn(
                new MimoForecastClient.Result(
                        Arrays.asList(new MimoForecastClient.Point(2024, 120.0, 100.0, 140.0),
                                new MimoForecastClient.Point(2025, 130.0, 105.0, 155.0)),
                        "区域需求总体平稳，2024 年小幅回升", "MiMo 结构化预测", "mimo-test"));

        ForecastPublishView view = forecastService.publishBatch("REGION", null, 2, "MIMO", "v1",
                Integer.valueOf(10), 0.20, LocalDate.of(2023, 12, 31), Long.valueOf(0));

        assertEquals("PUBLISHED", view.getStatus());
        assertEquals(2, view.getRanking().size(), "MiMo 批量也必须逐对象产出排行");
        assertNull(view.getEvaluation(), "MiMo 不写本地回测指标");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM forecast_eval WHERE snapshot_id = ?", Integer.class, view.getSnapshotId()));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM alert WHERE forecast_result_id IN"
                        + " (SELECT id FROM forecast_result WHERE snapshot_id = ?)", Integer.class,
                view.getSnapshotId()));
        assertTrue(view.getAnalysis().contains("MiMo 分析"), "模型分析要进入快照分析说明");
        String stored = jdbc.queryForObject(
                "SELECT analysis_note FROM forecast_snapshot WHERE id = ?", String.class, view.getSnapshotId());
        assertTrue(stored.contains("区域需求总体平稳"), "MiMo 分析要持久化到快照");
        assertTrue(view.getAdvice().stream().anyMatch(a -> a.getBasis().contains("未做本地回测")),
                "MiMo 结果必须提示没有本地回测，避免当成确定数值");

        IllegalArgumentException recalcError = assertThrows(IllegalArgumentException.class,
                () -> forecastService.recalc(view.getSnapshotId(), Long.valueOf(0)));
        assertTrue(recalcError.getMessage().contains("MiMo 批量"),
                "MiMo 批量快照不能整批本地复算，必须提示重新发起");
    }

    @Test
    void regionCandidatesNarrowByProvinceAndCity() {
        seedRegionSeries("江苏省", 30);
        seedRegionSeries("南京市", 30);
        seedRegionSeries("苏州市", 30);

        assertEquals(3, forecastService.candidates("REGION", 20, null, null).size(),
                "全国范围应返回全部区域");
        List<ForecastCandidateView> province = forecastService.candidates("REGION", 20, "江苏省", null);
        assertEquals(1, province.size(), "只选省份时只返回省级合计行");
        assertEquals("江苏省", province.get(0).getEntityName());
        List<ForecastCandidateView> city = forecastService.candidates("REGION", 20, "江苏省", "南京市");
        assertEquals(1, city.size(), "全市优先，精确到城市行");
        assertEquals("南京市", city.get(0).getEntityName());
    }

    // ---- seed ----

    private void seedRegionSeries(String region, int months) {
        String snapshotNo = "S-REGION-" + region;
        jdbc.update("INSERT INTO stat_snapshot (snapshot_no, metric_code, scope, window_start, window_end,"
                + " caliber_note, source_batch_ids, status, built_at)"
                + " VALUES (?, 'POSTING_TREND', '{}', '2021-01-01', '2023-12-31', 'test', '[1,2]', 'READY',"
                + " CURRENT_TIMESTAMP(3))", snapshotNo);
        Long snapshotId = jdbc.queryForObject("SELECT id FROM stat_snapshot WHERE snapshot_no = ?", Long.class,
                snapshotNo);
        for (int i = 0; i < months; i++) {
            LocalDate period = LocalDate.of(2021, 1, 1).plusMonths(i);
            jdbc.update("INSERT INTO stat_result (snapshot_id, entity_type, entity_id, region_code, period,"
                    + " metric_value, rank_no) VALUES (?, 'REGION', 0, ?, ?, ?, 1)",
                    snapshotId, region, period.toString(), 10.0 + i);
        }
    }

    private void seedHistory(long entityId, int months) {
        seedHistory("SKILL", entityId, months);
    }

    private void seedHistory(String entityType, long entityId, int months) {
        // REGION 口径来自 POSTING_TREND，JOB/SKILL 来自 *_HEAT；口径不匹配会被“无统计快照”拒绝。
        String metricCode = "REGION".equals(entityType) ? "POSTING_TREND" : "SKILL_HEAT";
        String snapshotNo = "S-" + entityType + "-" + entityId + "-" + months;
        jdbc.update("INSERT INTO stat_snapshot (snapshot_no, metric_code, scope, window_start, window_end,"
                + " caliber_note, source_batch_ids, status, built_at)"
                + " VALUES (?, ?, '{}', '2021-01-01', '2023-12-31', 'test', '[1,2]', 'READY',"
                + " CURRENT_TIMESTAMP(3))", snapshotNo, metricCode);
        Long snapshotId = jdbc.queryForObject("SELECT id FROM stat_snapshot WHERE snapshot_no = ?", Long.class,
                snapshotNo);
        for (int i = 0; i < months; i++) {
            LocalDate period = LocalDate.of(2021, 1, 1).plusMonths(i);
            jdbc.update("INSERT INTO stat_result (snapshot_id, entity_type, entity_id, region_code, period,"
                    + " metric_value, rank_no) VALUES (?, ?, ?, ?, ?, ?, 1)",
                    snapshotId, entityType, entityId, REGION, period.toString(), 10.0 + i);
        }
    }
}
