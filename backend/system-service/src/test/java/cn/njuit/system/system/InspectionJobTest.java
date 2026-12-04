package cn.njuit.system.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.njuit.system.SystemServiceApplication;
import cn.njuit.system.application.system.InspectionJob;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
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

/**
 * 每日巡检（T065）：人为制造孤儿版本、卡住批次与长期构建的预测，巡检必须各命中一条。
 *
 * <p>实现来源：T065 / ARCH-D4。
 */
@SpringBootTest(classes = SystemServiceApplication.class)
@Testcontainers
class InspectionJobTest {

    @Container
    static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>(DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql"))
                    .withDatabaseName("system_db")
                    .withUsername("test")
                    .withPassword("test")
                    .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private InspectionJob inspectionJob;

    @BeforeEach
    void setUp() {
        grantCrossSchema();
        jdbc.update("INSERT INTO sys_user (id, username, display_name, password_hash, status)"
                + " VALUES (1, 'system', '巡检账号', '{plain}p', 'ACTIVE')"
                + " ON DUPLICATE KEY UPDATE username = username");
        jdbc.execute("TRUNCATE TABLE audit_log");
        jdbc.execute("CREATE TABLE IF NOT EXISTS data_db.record_version ("
                + " id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                + " entity_type VARCHAR(32) NOT NULL, entity_id BIGINT UNSIGNED NOT NULL)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS data_db.job_posting ("
                + " id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS data_db.import_batch ("
                + " id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                + " status VARCHAR(20) NOT NULL, created_at DATETIME(3) NOT NULL)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS ai_db.forecast_snapshot ("
                + " id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                + " status VARCHAR(20) NOT NULL, created_at DATETIME(3) NOT NULL)");
        jdbc.execute("TRUNCATE TABLE data_db.record_version");
        jdbc.execute("TRUNCATE TABLE ai_db.forecast_snapshot");
        jdbc.execute("TRUNCATE TABLE data_db.import_batch");
        jdbc.execute("TRUNCATE TABLE data_db.job_posting");
    }

    /** 用 root 一次性开库并授权，避免 app 用户跨库建表被拒。 */
    private void grantCrossSchema() {
        String rootUrl = "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306)
                + "/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        try (Connection conn = DriverManager.getConnection(rootUrl, "root", "test");
                Statement st = conn.createStatement()) {
            st.execute("CREATE DATABASE IF NOT EXISTS data_db");
            st.execute("CREATE DATABASE IF NOT EXISTS ai_db");
            st.execute("GRANT ALL PRIVILEGES ON data_db.* TO 'test'@'%'");
            st.execute("GRANT ALL PRIVILEGES ON ai_db.* TO 'test'@'%'");
        } catch (SQLException ex) {
            throw new IllegalStateException("跨库授权失败", ex);
        }
    }

    @Test
    void detectsOrphanVersionStalledBatchAndLongForecast() {
        jdbc.update("INSERT INTO data_db.record_version (entity_type, entity_id) VALUES ('POSTING', 9999)");
        jdbc.update("INSERT INTO data_db.import_batch (status, created_at) VALUES ('REVIEWING', ?)",
                LocalDateTime.now().minusHours(3));
        jdbc.update("INSERT INTO ai_db.forecast_snapshot (status, created_at) VALUES ('BUILDING', ?)",
                LocalDateTime.now().minusHours(2));

        List<InspectionJob.Finding> findings = inspectionJob.runOnce();

        assertTrue(containsCode(findings, "ORPHAN_VERSION"), "应发现孤儿版本");
        assertTrue(containsCode(findings, "STALLED_BATCH"), "应发现卡住的批次");
        assertTrue(containsCode(findings, "LONG_FORECAST"), "应发现长期构建的预测");
        for (InspectionJob.Finding finding : findings) {
            assertEquals("WARN", finding.getLevel());
        }

        String detail = jdbc.queryForObject(
                "SELECT detail FROM audit_log WHERE object_type = 'INSPECTION' ORDER BY id DESC LIMIT 1",
                String.class);
        assertTrue(detail.contains("ORPHAN_VERSION") && detail.contains("LONG_FORECAST"),
                "巡检结果必须落审计可查");
    }

    @Test
    void reportsCleanWhenNothingWrong() {
        List<InspectionJob.Finding> findings = inspectionJob.runOnce();

        assertTrue(findings.isEmpty());
        String detail = jdbc.queryForObject(
                "SELECT detail FROM audit_log WHERE object_type = 'INSPECTION' ORDER BY id DESC LIMIT 1",
                String.class);
        assertTrue(detail.contains("findings"));
    }

    private boolean containsCode(List<InspectionJob.Finding> findings, String code) {
        for (InspectionJob.Finding finding : findings) {
            if (code.equals(finding.getCode())) {
                return true;
            }
        }
        return false;
    }
}
