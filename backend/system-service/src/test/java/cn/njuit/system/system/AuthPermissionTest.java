package cn.njuit.system.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.njuit.system.SystemServiceApplication;
import cn.njuit.system.application.audit.AuditService;
import cn.njuit.system.application.system.AuthService;
import cn.njuit.system.application.system.AuthorizationService;
import cn.njuit.system.application.system.CurrentUser;
import cn.njuit.system.application.system.LoginResult;
import cn.njuit.system.security.PermissionCache;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 认证、权限与越权拒绝（AC-21）。
 *
 * <p>实现来源：T041。五类角色矩阵覆盖：系统管理员 / 安全管理员 / 审计员 / 专业负责人 / 教师。
 */
@SpringBootTest(classes = SystemServiceApplication.class)
@Testcontainers
class AuthPermissionTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("system_db")
            .withUsername("test")
            .withPassword("test")
            // 容器开启 binlog 时普通用户无法建触发器，显式放开（仅测试容器）
            .withCommand("--log-bin-trust-function-creators=1");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private AuthService authService;

    @Autowired
    private AuthorizationService authorizationService;

    @Autowired
    private PermissionCache permissionCache;

    @Autowired
    private AuditService auditService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanAndSeed() {
        // audit_log 由触发器保护不可 DELETE，测试清场用 TRUNCATE（不触发行级触发器）
        jdbc.execute("TRUNCATE TABLE audit_log");
        jdbc.update("DELETE FROM sys_user_role");
        jdbc.update("DELETE FROM sys_role_permission");
        jdbc.update("DELETE FROM sys_permission");
        jdbc.update("DELETE FROM sys_role");
        jdbc.update("DELETE FROM sys_user");
        permissionCache.evictAll();

        insertUser(1L, "admin", "ADMIN");
        insertUser(2L, "safety", "SAFETY");
        insertUser(3L, "auditor", "AUDITOR");
        insertUser(4L, "leader", "LEADER");
        insertUser(5L, "teacher", "TEACHER");

        insertRole(1L, "SYS_ADMIN", "SYSTEM_ADMIN");
        insertRole(2L, "SAFETY_ADMIN", "SAFETY_ADMIN");
        insertRole(3L, "AUDITOR", "AUDITOR");
        insertRole(4L, "MAJOR_LEAD", "MAJOR_LEAD");
        insertRole(5L, "TEACHER", "TEACHER");

        insertPerm(1L, "masterdata_view", "数据查看", "VIEW");
        insertPerm(2L, "import_manage", "数据导入", "WRITE");
        insertPerm(3L, "audit_view", "审计查看", "VIEW");
        insertPerm(4L, "review_decide", "建议评审", "DECIDE");
        insertPerm(5L, "audit_export", "审计导出", "EXPORT");

        grantRole(1L, 1L);
        grantRole(2L, 2L);
        grantRole(3L, 3L);
        grantRole(4L, 4L);
        grantRole(5L, 5L);

        // 系统管理员：全量；安全管理员：复核/权限；审计员：只读审计；专业负责人：评审；教师：只读
        grantPerm(1L, 1L);
        grantPerm(1L, 2L);
        grantPerm(1L, 3L);
        grantPerm(1L, 4L);
        grantPerm(2L, 4L);
        grantPerm(2L, 2L);
        grantPerm(3L, 1L);
        grantPerm(3L, 3L);
        grantPerm(3L, 5L);
        grantPerm(4L, 1L);
        grantPerm(4L, 4L);
        grantPerm(5L, 1L);
    }

    private void insertUser(long id, String username, String display) {
        jdbc.update("INSERT INTO sys_user (id, username, display_name, password_hash, status)"
                + " VALUES (?, ?, ?, ?, 'ACTIVE')", id, username, display, "x");
    }

    private void insertRole(long id, String code, String type) {
        jdbc.update("INSERT INTO sys_role (id, role_code, role_name, role_type, built_in)"
                + " VALUES (?, ?, ?, ?, 1)", id, code, code, type);
    }

    private void insertPerm(long id, String code, String name, String action) {
        jdbc.update("INSERT INTO sys_permission (id, perm_code, perm_name, module, action)"
                + " VALUES (?, ?, ?, 'SYSTEM', ?)", id, code, name, action);
    }

    private void grantRole(long userId, long roleId) {
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id, granted_by, status)"
                + " VALUES (?, ?, 1, 'ACTIVE')", userId, roleId);
    }

    private void grantPerm(long roleId, long permId) {
        jdbc.update("INSERT INTO sys_role_permission (role_id, perm_id, granted_by) VALUES (?, ?, 1)",
                roleId, permId);
    }

    @Test
    void teacherImportIsDeniedAndAudited() {
        assertThrows(AccessDeniedException.class,
                () -> authorizationService.require(5L, "import_manage", "import", "42"));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT result, event_type, object_type, object_id FROM audit_log"
                        + " WHERE user_id = ? ORDER BY id DESC LIMIT 1", 5L);
        assertEquals("DENIED", row.get("result"));
        assertEquals("OTHER", row.get("event_type"));
        assertEquals("PERMISSION", row.get("object_type"));
        assertTrue(String.valueOf(row.get("object_id")).startsWith("import:"));
    }

    @Test
    void auditorIsReadOnly() {
        authorizationService.require(3L, "masterdata_view", "stats", "1");
        assertThrows(AccessDeniedException.class,
                () -> authorizationService.require(3L, "import_manage", "import", "1"));
        Integer denied = jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE user_id = 3 AND result = 'DENIED'",
                Integer.class);
        assertEquals(1, denied.intValue());
    }

    @Test
    void auditorCanViewAndExportAudit() {
        // 回归：种子权限码为小写 module_action，审计员查看审计日志曾被误判为写权限
        authorizationService.require(3L, "audit_view", "AUDIT_LOG", "*");
        authorizationService.require(3L, "audit_export", "AUDIT_LOG", "*");
    }

    @Test
    void auditorWriteIsDeniedEvenIfMisconfigured() {
        jdbc.update("INSERT INTO sys_permission (id, perm_code, perm_name, module, action)"
                + " VALUES (77, 'source_manage', '数据源管理', 'data', 'WRITE')");
        jdbc.update("INSERT INTO sys_role_permission (role_id, perm_id, granted_by) VALUES (3, 77, 1)");
        permissionCache.evict(3L);

        assertThrows(AccessDeniedException.class,
                () -> authorizationService.require(3L, "source_manage", "SOURCE", "1"));
    }

    @Test
    void permissionCacheReusesWithinTtlAndReloadsAfterExpiry() {
        MutableClock clock = new MutableClock(Instant.parse("2026-03-01T00:00:00Z"));
        permissionCache.setClock(clock);

        assertEquals(1, authorizationService.permissions(5L).size());

        // 新授予写权限后，缓存 TTL 内仍拒绝
        jdbc.update("INSERT INTO sys_permission (id, perm_code, perm_name, module, action)"
                + " VALUES (99, 'FORECAST_PUBLISH', '预测发布', 'AI', 'PUBLISH')");
        jdbc.update("INSERT INTO sys_role_permission (role_id, perm_id, granted_by) VALUES (5, 99, 1)");
        assertThrows(AccessDeniedException.class,
                () -> authorizationService.require(5L, "FORECAST_PUBLISH", "forecast", "1"));

        // 过期后重新加载，权限生效
        clock.advanceSeconds(301);
        authorizationService.require(5L, "FORECAST_PUBLISH", "forecast", "1");
    }

    @Test
    void loginIssuesTokenAndRecordsFailures() {
        insertUser(6L, "teacher2", "TEACHER2");
        grantRole(6L, 5L);
        LoginResult result = authService.login("teacher2", "x");
        assertNotNull(result.getToken());
        CurrentUser current = authService.verify(result.getToken());
        assertEquals("teacher2", current.getUsername());

        assertThrows(IllegalArgumentException.class, () -> authService.login("teacher2", "bad"));
        Integer fails = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'LOGIN_FAIL'", Integer.class);
        assertTrue(fails >= 1);
    }

    /** 可推进的测试时钟。 */
    static class MutableClock extends Clock {

        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    /** 避免未使用导入告警。 */
    @SuppressWarnings("unused")
    private static final List<String> ROLES = java.util.Arrays.asList("SYSTEM_ADMIN", "SAFETY_ADMIN", "AUDITOR",
            "MAJOR_LEAD", "TEACHER");
}
