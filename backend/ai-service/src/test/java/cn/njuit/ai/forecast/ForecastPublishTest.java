package cn.njuit.ai.forecast;

import cn.njuit.ai.AiServiceApplication;
import cn.njuit.ai.application.forecast.ForecastPublishView;
import cn.njuit.ai.application.forecast.ForecastService;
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
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ForecastService forecastService;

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
        seedHistory(7L, 36);
        seedHistory(8L, 5);
    }

    @Test
    void publishBindsModelAndSnapshot() {
        ForecastPublishView view = forecastService.publish("SKILL", Long.valueOf(7), REGION, 2, "LINEAR", "v1",
                LocalDate.of(2023, 12, 31), Long.valueOf(1));

        assertEquals("PUBLISHED", view.getStatus());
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

    // ---- seed ----

    private void seedHistory(long entityId, int months) {
        jdbc.update("INSERT INTO stat_snapshot (snapshot_no, metric_code, scope, window_start, window_end,"
                + " caliber_note, source_batch_ids, status, built_at)"
                + " VALUES (?, 'SKILL_HEAT', '{}', '2021-01-01', '2023-12-31', 'test', '[1,2]', 'READY',"
                + " CURRENT_TIMESTAMP(3))", "S-" + entityId + "-" + months);
        Long snapshotId = jdbc.queryForObject("SELECT id FROM stat_snapshot WHERE snapshot_no = ?", Long.class,
                "S-" + entityId + "-" + months);
        for (int i = 0; i < months; i++) {
            LocalDate period = LocalDate.of(2021, 1, 1).plusMonths(i);
            jdbc.update("INSERT INTO stat_result (snapshot_id, entity_type, entity_id, region_code, period,"
                    + " metric_value, rank_no) VALUES (?, 'SKILL', ?, ?, ?, ?, 1)",
                    snapshotId, entityId, REGION, period.toString(), 10.0 + i);
        }
    }
}
