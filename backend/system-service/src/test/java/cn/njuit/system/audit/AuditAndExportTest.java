package cn.njuit.system.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.njuit.system.application.audit.AuditService;
import cn.njuit.system.application.audit.AuditUnavailableException;
import cn.njuit.system.application.system.AuthService;
import cn.njuit.system.application.system.LoginResult;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 审计写入、只读不可改与报表导出（AC-20 / AC-22）。
 *
 * <p>实现来源：T043（测试先行）。
 */
@Testcontainers
@SpringBootTest(classes = cn.njuit.system.SystemServiceApplication.class)
class AuditAndExportTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
                    DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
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
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private AuditService auditService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanAndSeed() {
        jdbc.execute("TRUNCATE TABLE audit_log");
        jdbc.update("DELETE FROM sys_user_role");
        jdbc.update("DELETE FROM sys_role_permission");
        jdbc.update("DELETE FROM sys_permission");
        jdbc.update("DELETE FROM sys_role");
        jdbc.update("DELETE FROM sys_user");
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, display_name, status,"
                + " created_at, updated_at) VALUES (1, 'admin', '{plain}secret', '管理员', 'ACTIVE',"
                + " CURRENT_TIMESTAMP(3), CURRENT_TIMESTAMP(3))");
    }

    @Test
    void auditRowsCannotBeUpdatedOrDeleted() {
        auditService.record("LOGIN", "SUCCESS", 1L, "admin", "USER", "1", "{}");
        Long id = jdbc.queryForObject("SELECT id FROM audit_log ORDER BY id DESC LIMIT 1", Long.class);

        assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE audit_log SET result = 'FAIL' WHERE id = ?", id));
        assertThrows(DataAccessException.class,
                () -> jdbc.update("DELETE FROM audit_log WHERE id = ?", id));

        // 越权尝试本身也要留痕：以 DENIED 记一条，内容可查
        auditService.recordDenied(1L, "admin", "DATA_IMPORT", "POSTING", "9");
        List<Map<String, Object>> rows = auditService.latest(1);
        assertEquals("DENIED", rows.get(0).get("result"));
        assertEquals("OTHER", rows.get(0).get("event_type"));
    }

    @Test
    void recordPersistsTraceIdFromMdc() {
        org.slf4j.MDC.put(cn.njuit.common.web.TraceId.MDC_KEY, "trace-import-0001");
        try {
            auditService.record("DATA_IMPORT", "SUCCESS", 1L, "admin", "BATCH", "9", "{}");
        } finally {
            org.slf4j.MDC.remove(cn.njuit.common.web.TraceId.MDC_KEY);
        }
        String requestId = jdbc.queryForObject(
                "SELECT request_id FROM audit_log ORDER BY id DESC LIMIT 1", String.class);
        assertEquals("trace-import-0001", requestId);
    }

    @Test
    void exportMatchesLogsAndIsItselfAudited() {
        auditService.record("LOGIN", "SUCCESS", 1L, "admin", "USER", "1", "{\"ip\":\"127.0.0.1\"}");
        auditService.record("DATA_IMPORT", "SUCCESS", 1L, "admin", "BATCH", "7", "{\"rows\":2}");
        auditService.record("OTHER", "DENIED", 1L, "admin", "PERMISSION", "POSTING:9", "{}");

        String csv = auditService.exportCsv(LocalDate.now(), LocalDate.now());
        assertNotNull(csv);
        assertTrue(csv.startsWith("时间,用户,事件,对象,结果"), "表头固定：" + csv);
        assertTrue(csv.contains("LOGIN"), csv);
        assertTrue(csv.contains("DATA_IMPORT"), csv);
        assertTrue(csv.contains("DENIED"), csv);

        // 导出动作本身必须入审计
        List<Map<String, Object>> latest = auditService.latest(1);
        assertEquals("EXPORT", latest.get(0).get("object_type"));
        assertEquals("SUCCESS", latest.get(0).get("result"));
    }

    @Test
    void exportRejectsInvalidRange() {
        assertThrows(IllegalArgumentException.class,
                () -> auditService.exportCsv(LocalDate.now(), LocalDate.now().minusDays(1)));
    }

    @Test
    void auditUnavailableBlocksBookkeeping() {
        jdbc.execute("RENAME TABLE audit_log TO audit_log_backup");
        try {
            AuditUnavailableException ex = assertThrows(AuditUnavailableException.class,
                    () -> authService.login("admin", "secret", "127.0.0.1"));
            assertEquals(cn.njuit.common.web.ErrorCode.AUDIT_UNAVAILABLE, ex.errorCode());
        } finally {
            jdbc.execute("RENAME TABLE audit_log_backup TO audit_log");
        }
    }
}
