// Implements: [T008][ARCH-D2] 全库迁移校验：Testcontainers 起 MySQL 8.0.36，按服务分别执行 Flyway 迁移，
// 校验 4 个 schema 的表数、关键约束与审计日志不可改（INV-02、CONSTRAINT-28）。
package cn.njuit.system.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigrationConstraintTest {

    private static final String IMAGE = "docker.m.daocloud.io/library/mysql:8.0.36";
    private static final String[] SCHEMAS = {"data_db", "ai_db", "curriculum_db", "system_db"};

    private static MySQLContainer<?> mysql;
    private static String baseUrl;

    @BeforeAll
    static void startDatabase() throws Exception {
        mysql = new MySQLContainer<>(DockerImageName.parse(IMAGE).asCompatibleSubstituteFor("mysql"))
                .withDatabaseName("bootstrap")
                .withUsername("root")
                .withPassword("rootpw");
        mysql.start();
        baseUrl = "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306)
                + "/?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC&characterEncoding=UTF-8";
        try (Connection conn = DriverManager.getConnection(baseUrl, "root", "rootpw");
             Statement st = conn.createStatement()) {
            for (String schema : SCHEMAS) {
                st.execute("CREATE DATABASE " + schema
                        + " DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            }
        }
    }

    @AfterAll
    static void stopDatabase() {
        if (mysql != null) {
            mysql.stop();
        }
    }

    @Test
    void allSchemasMigrateAndHaveExpectedTableCounts() {
        migrate("data_db", "../data-service/src/main/resources/db/migration");
        migrate("ai_db", "../ai-service/src/main/resources/db/migration");
        migrate("curriculum_db", "../curriculum-service/src/main/resources/db/migration");
        migrate("system_db", "../system-service/src/main/resources/db/migration");

        assertEquals(18, tableCount("data_db"));
        assertEquals(8, tableCount("ai_db"));
        assertEquals(6, tableCount("curriculum_db"));
        assertEquals(7, tableCount("system_db"));
    }

    @Test
    void auditLogRejectsUpdateAndDelete() throws Exception {
        migrate("system_db", "../system-service/src/main/resources/db/migration");
        try (Connection conn = connection("system_db");
             Statement st = conn.createStatement()) {
            st.execute("INSERT INTO sys_user (username, display_name, password_hash) VALUES ('u1','用户一','x')");
            st.execute("INSERT INTO audit_log (user_id, username, event_type, result) "
                    + "VALUES (1,'u1','LOGIN','SUCCESS')");
            SQLException update = assertThrows(SQLException.class,
                    () -> st.execute("UPDATE audit_log SET result='FAILED' WHERE id=1"));
            assertTrue(update.getMessage().contains("append-only"), update.getMessage());
            SQLException delete = assertThrows(SQLException.class,
                    () -> st.execute("DELETE FROM audit_log WHERE id=1"));
            assertTrue(delete.getMessage().contains("append-only"), delete.getMessage());
        }
    }

    @Test
    void reviewRequestRejectsSelfReview() throws Exception {
        migrate("system_db", "../system-service/src/main/resources/db/migration");
        try (Connection conn = connection("system_db");
             Statement st = conn.createStatement()) {
            st.execute("INSERT INTO sys_user (username, display_name, password_hash) VALUES ('a1','甲','x')");
            st.execute("INSERT INTO sys_user (username, display_name, password_hash) VALUES ('a2','乙','x')");
            st.execute("INSERT INTO review_request (review_no, review_type, object_type, object_id, requested_by) "
                    + "VALUES ('R-1','OVERWRITE_IMPORT','IMPORT_BATCH','1',1)");
            SQLException self = assertThrows(SQLException.class,
                    () -> st.execute("UPDATE review_request SET reviewed_by=1 WHERE id=1"));
            assertTrue(self.getMessage().contains("ck_review_not_self"), self.getMessage());
            st.execute("UPDATE review_request SET reviewed_by=2, status='APPROVED' WHERE id=1");
        }
    }

    @Test
    void forecastCheckAndGeneratedColumnWork() throws Exception {
        migrate("ai_db", "../ai-service/src/main/resources/db/migration");
        try (Connection conn = connection("ai_db");
             Statement st = conn.createStatement()) {
            st.execute("INSERT INTO forecast_model (model_code, model_name, version, algorithm, created_by) "
                    + "VALUES ('holt','Holt','1.0.0','Holt',1)");
            assertThrows(SQLException.class, () -> st.execute(
                    "INSERT INTO forecast_snapshot (snapshot_no, model_id, scope, horizon_years, data_cutoff_date, "
                            + "source_batch_ids, row_count, snapshot_hash, created_by) "
                            + "VALUES ('S0',1,'{}',0,'2024-09-29','[]',0,'h',1)"));
            st.execute("INSERT INTO forecast_snapshot (snapshot_no, model_id, scope, horizon_years, data_cutoff_date, "
                    + "source_batch_ids, row_count, snapshot_hash, created_by) "
                    + "VALUES ('S1',1,'{}',2,'2024-09-29','[]',0,'h',1)");
            assertThrows(SQLException.class, () -> st.execute(
                    "INSERT INTO forecast_result (snapshot_id, entity_type, entity_id, region_code, forecast_year, "
                            + "value, lower_bound, upper_bound, method_note) "
                            + "VALUES (1,'SKILL',1,'江苏/南京',2025,100,1,10,'holt')"));
        }
    }

    @Test
    void dedupeAndForeignKeysEnforced() throws Exception {
        migrate("data_db", "../data-service/src/main/resources/db/migration");
        try (Connection conn = connection("data_db");
             Statement st = conn.createStatement()) {
            st.execute("INSERT INTO data_source (source_code, source_name, source_type, authorized) "
                    + "VALUES ('ZL','智联招聘','PLATFORM_PUBLIC',1)");
            assertThrows(SQLException.class, () -> st.execute(
                    "INSERT INTO data_source (source_code, source_name, source_type, authorized) "
                            + "VALUES ('ZL','重复','PLATFORM_PUBLIC',1)"));
            assertThrows(SQLException.class, () -> st.execute(
                    "INSERT INTO enterprise (source_id, enterprise_name, name_norm, region_province, region_city, "
                            + "imported_at, imported_by) VALUES (999,'不存在','不存在','江苏','南京',NOW(3),1)"));
        }
    }

    private static void migrate(String schema, String relativeLocation) {
        Path dir = Paths.get(relativeLocation).toAbsolutePath().normalize();
        String location = "filesystem:" + dir.toString().replace('\\', '/');
        Flyway.configure()
                .dataSource(url(schema), "root", "rootpw")
                .locations(location)
                .load()
                .migrate();
    }

    private static String url(String schema) {
        return "jdbc:mysql://" + mysql.getHost() + ":" + mysql.getMappedPort(3306) + "/" + schema
                + "?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC&characterEncoding=UTF-8";
    }

    private static Connection connection(String schema) throws SQLException {
        return DriverManager.getConnection(url(schema), "root", "rootpw");
    }

    private static int tableCount(String schema) {
        try (Connection conn = connection(schema);
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM information_schema.tables "
                     + "WHERE table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history' AND table_schema='"
                     + schema + "'")) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
