package cn.njuit.system.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.njuit.system.SystemServiceApplication;
import cn.njuit.system.application.system.AuthService;
import cn.njuit.system.application.user.CreateUserCommand;
import cn.njuit.system.application.user.UserAdminService;
import cn.njuit.system.application.user.UserView;
import cn.njuit.system.security.PermissionCache;
import java.util.Arrays;
import java.util.Collections;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 账号新增与停用（AC-28）。
 *
 * <p>实现来源：T079。覆盖：口令哈希、角色授予、审计留痕、重复账号、越权拒绝、
 * 自我保护、最后一个系统管理员保护、逻辑删除的可追溯性，以及 HTTP 接口映射。
 */
@SpringBootTest(classes = SystemServiceApplication.class)
@AutoConfigureMockMvc
@Testcontainers
class UserAdminTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    private static final java.util.List<String> SYSTEM_ADMIN_ROLES =
            Collections.singletonList("SYSTEM_ADMIN");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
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
    private UserAdminService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private PermissionCache permissionCache;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void cleanAndSeed() {
        jdbc.execute("TRUNCATE TABLE audit_log");
        jdbc.update("DELETE FROM sys_user_role");
        jdbc.update("DELETE FROM sys_role_permission");
        jdbc.update("DELETE FROM sys_permission");
        jdbc.update("DELETE FROM sys_role");
        jdbc.update("DELETE FROM sys_user");
        permissionCache.evictAll();

        insertUser(1L, "admin", "系统管理员", "{plain}admin123", "ACTIVE");
        insertUser(2L, "teacher", "张老师", "{plain}teach123", "ACTIVE");
        insertUser(5L, "admin2", "第二管理员", "{plain}admin123", "ACTIVE");

        insertRole(1L, "SYSTEM_ADMIN", "系统管理员", "SYSTEM_ADMIN");
        insertRole(2L, "TEACHER", "教师", "TEACHER");
        insertRole(3L, "DATA_ANALYST", "数据分析员", "ANALYST");

        grantRole(1L, 1L);
        grantRole(2L, 2L);
        grantRole(5L, 1L);
    }

    private void insertUser(long id, String username, String display, String passwordHash, String status) {
        jdbc.update("INSERT INTO sys_user (id, username, display_name, password_hash, status)"
                + " VALUES (?, ?, ?, ?, ?)", id, username, display, passwordHash, status);
    }

    private void insertRole(long id, String code, String name, String type) {
        jdbc.update("INSERT INTO sys_role (id, role_code, role_name, role_type, built_in)"
                + " VALUES (?, ?, ?, ?, 1)", id, code, name, type);
    }

    private void grantRole(long userId, long roleId) {
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id, granted_by, status)"
                + " VALUES (?, ?, 1, 'ACTIVE')", userId, roleId);
    }

    private CreateUserCommand command(String username, String displayName, String password,
            java.util.List<String> roleCodes) {
        CreateUserCommand command = new CreateUserCommand();
        command.setUsername(username);
        command.setDisplayName(displayName);
        command.setPassword(password);
        command.setRoleCodes(roleCodes);
        return command;
    }

    @Test
    void createUserHashesPasswordAndGrantsRoles() {
        UserView created = userService.createUser(
                command("newteacher", "王老师", "teach2026", Collections.singletonList("TEACHER")),
                1L, "admin", SYSTEM_ADMIN_ROLES);

        assertNotNull(created);
        assertEquals("ACTIVE", created.getStatus());
        assertEquals(Collections.singletonList("TEACHER"), created.getRoles());

        String hash = jdbc.queryForObject(
                "SELECT password_hash FROM sys_user WHERE id = ?", String.class, created.getId());
        assertTrue(hash.startsWith("$2a$") || hash.startsWith("$2b$"), "口令必须 BCrypt 存储");
        assertFalse(hash.contains("teach2026"), "口令不能明文落库");

        // 新账号可用初始口令登录，角色随 JWT 下发
        Long userId = authService.login("newteacher", "teach2026").getUserId();
        assertEquals(created.getId(), userId.longValue());

        Integer audited = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'PERM_GRANT' AND object_id = ?",
                Integer.class, String.valueOf(created.getId()));
        assertEquals(1, audited.intValue());
    }

    @Test
    void createUserRejectsDuplicateUsername() {
        CreateUserCommand command = command("newteacher", "王老师", "teach2026",
                Collections.singletonList("TEACHER"));
        userService.createUser(command, 1L, "admin", SYSTEM_ADMIN_ROLES);

        assertThrows(DuplicateKeyException.class,
                () -> userService.createUser(command, 1L, "admin", SYSTEM_ADMIN_ROLES));
    }

    @Test
    void createUserValidatesPasswordAndRoles() {
        assertThrows(IllegalArgumentException.class, () -> userService.createUser(
                command("shortpwd", "短口令", "1234567", Collections.singletonList("TEACHER")),
                1L, "admin", SYSTEM_ADMIN_ROLES));
        assertThrows(IllegalArgumentException.class, () -> userService.createUser(
                command("norole", "无角色", "password123", Collections.<String>emptyList()),
                1L, "admin", SYSTEM_ADMIN_ROLES));
        assertThrows(IllegalArgumentException.class, () -> userService.createUser(
                command("bad role", "未知角色", "password123", Collections.singletonList("NO_SUCH_ROLE")),
                1L, "admin", SYSTEM_ADMIN_ROLES));
        assertThrows(IllegalArgumentException.class, () -> userService.createUser(
                command("ab", "账号过短", "password123", Collections.singletonList("TEACHER")),
                1L, "admin", SYSTEM_ADMIN_ROLES));
    }

    @Test
    void deleteUserDisablesAccountRevokesRolesAndKeepsHistory() {
        // 停用前可以登录
        assertEquals(2L, authService.login("teacher", "teach123").getUserId().longValue());

        UserView deleted = userService.deleteUser(2L, 1L, "admin", SYSTEM_ADMIN_ROLES);

        assertEquals("DISABLED", deleted.getStatus());
        assertEquals(Collections.emptyList(), deleted.getRoles());
        assertThrows(IllegalArgumentException.class, () -> authService.login("teacher", "teach123"));
        assertEquals("DISABLED", jdbc.queryForObject(
                "SELECT status FROM sys_user WHERE id = 2", String.class));
        assertEquals("REVOKED", jdbc.queryForObject(
                "SELECT status FROM sys_user_role WHERE user_id = 2", String.class));
        Integer audited = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'PERM_REVOKE' AND object_id = '2'",
                Integer.class);
        assertEquals(1, audited.intValue());

        // 重复停用幂等，不重复写审计
        assertEquals("DISABLED", userService.deleteUser(2L, 1L, "admin", SYSTEM_ADMIN_ROLES).getStatus());
        Integer repeated = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE event_type = 'PERM_REVOKE' AND object_id = '2'",
                Integer.class);
        assertEquals(1, repeated.intValue());
    }

    @Test
    void cannotDeleteSelf() {
        assertThrows(IllegalStateException.class,
                () -> userService.deleteUser(1L, 1L, "admin", SYSTEM_ADMIN_ROLES));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM sys_user WHERE id = 1", String.class));
    }

    @Test
    void cannotDeleteLastActiveSystemAdmin() {
        // 先停用第二个管理员，再尝试停用最后一个
        userService.deleteUser(5L, 1L, "admin", SYSTEM_ADMIN_ROLES);

        assertThrows(IllegalStateException.class,
                () -> userService.deleteUser(1L, 2L, "teacher", SYSTEM_ADMIN_ROLES));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "SELECT status FROM sys_user WHERE id = 1", String.class));
    }

    @Test
    void nonSystemAdminCannotManageAccounts() {
        CreateUserCommand command = command("newteacher", "王老师", "teach2026",
                Collections.singletonList("TEACHER"));
        java.util.List<String> teacherRoles = Collections.singletonList("TEACHER");

        assertThrows(AccessDeniedException.class,
                () -> userService.createUser(command, 2L, "teacher", teacherRoles));
        assertThrows(AccessDeniedException.class,
                () -> userService.deleteUser(5L, 2L, "teacher", teacherRoles));
    }

    @Test
    void deleteUnknownUserIsNotFound() {
        assertThrows(NoSuchElementException.class,
                () -> userService.deleteUser(999L, 1L, "admin", SYSTEM_ADMIN_ROLES));
    }

    @Test
    void createUserEndpointCreatesAccount() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .header("X-User-Id", "1")
                        .header("X-User-Name", "admin")
                        .header("X-User-Roles", "SYSTEM_ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"webuser\",\"displayName\":\"网页新增\","
                                + "\"password\":\"webpass123\",\"roleCodes\":[\"TEACHER\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("webuser"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.roles[0]").value("TEACHER"));
    }

    @Test
    void createUserEndpointRejectsNonSystemAdmin() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .header("X-User-Id", "2")
                        .header("X-User-Name", "teacher")
                        .header("X-User-Roles", "TEACHER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"webuser\",\"displayName\":\"网页新增\","
                                + "\"password\":\"webpass123\",\"roleCodes\":[\"TEACHER\"]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2002));
    }

    @Test
    void createUserEndpointMapsDuplicateTo409() throws Exception {
        String body = "{\"username\":\"webuser\",\"displayName\":\"网页新增\","
                + "\"password\":\"webpass123\",\"roleCodes\":[\"TEACHER\"]}";
        mockMvc.perform(post("/api/v1/users")
                        .header("X-User-Id", "1").header("X-User-Name", "admin")
                        .header("X-User-Roles", "SYSTEM_ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/users")
                        .header("X-User-Id", "1").header("X-User-Name", "admin")
                        .header("X-User-Roles", "SYSTEM_ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(3003));
    }

    @Test
    void deleteUserEndpointDisablesAccount() throws Exception {
        mockMvc.perform(delete("/api/v1/users/2")
                        .header("X-User-Id", "1")
                        .header("X-User-Name", "admin")
                        .header("X-User-Roles", "SYSTEM_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"))
                .andExpect(jsonPath("$.data.roles").isEmpty());
    }

    /** 避免未使用导入告警：角色集合仅用于说明六类角色。 */
    @SuppressWarnings("unused")
    private static final java.util.List<String> ALL_ROLES = Arrays.asList("SYSTEM_ADMIN", "SAFETY_ADMIN",
            "AUDITOR", "MAJOR_LEAD", "TEACHER", "DATA_ANALYST");
}
