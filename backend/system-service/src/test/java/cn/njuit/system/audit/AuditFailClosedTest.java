package cn.njuit.system.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.njuit.common.web.TraceId;
import cn.njuit.system.SystemServiceApplication;
import cn.njuit.system.application.audit.AuditUnavailableException;
import cn.njuit.system.application.user.UserAdminService;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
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
 * 审计失败阻断联调（AC-20）。
 *
 * <p>审计库不可写时，主操作必须失败并回滚，不能出现「业务成功但无账可查」；
 * 同时告警日志必须带 traceId，便于从响应编号追到日志。
 *
 * <p>实现来源：T060。
 */
@SpringBootTest(classes = SystemServiceApplication.class)
@Testcontainers
class AuditFailClosedTest {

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
    private UserAdminService userAdminService;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        restoreAuditTable();
        jdbc.execute("TRUNCATE TABLE audit_log");
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (9001)");
        jdbc.update("DELETE FROM sys_user WHERE id = 9001");
        jdbc.update("DELETE FROM sys_role WHERE role_code IN ('TEACHER','AUDITOR')");
        jdbc.update("INSERT INTO sys_user (id, username, display_name, password_hash, status)"
                + " VALUES (1, 'operator', '操作人', '{plain}p', 'ACTIVE')"
                + " ON DUPLICATE KEY UPDATE username = username");
        jdbc.update("INSERT INTO sys_user (id, username, display_name, password_hash, status)"
                + " VALUES (9001, 'auditprobe', '审计探针', '{plain}p', 'ACTIVE')");
        jdbc.update("INSERT INTO sys_role (role_code, role_name, role_type) VALUES ('TEACHER', '教师', 'TEACHER')");
        jdbc.update("INSERT INTO sys_role (role_code, role_name, role_type) VALUES ('AUDITOR', '审计员', 'AUDITOR')");

        Logger logger = (Logger) LoggerFactory.getLogger("cn.njuit.system.application.audit.AuditService");
        appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        MDC.put(TraceId.MDC_KEY, "trace-audit-fail-0001");
    }

    @AfterEach
    void tearDown() {
        MDC.remove(TraceId.MDC_KEY);
        restoreAuditTable();
        jdbc.execute("TRUNCATE TABLE audit_log");
    }

    /** 故障注入把 audit_log 改名后，要在下个用例前恢复，避免「表不存在」污染。 */
    private void restoreAuditTable() {
        Integer live = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables"
                + " WHERE table_schema = DATABASE() AND table_name = 'audit_log'", Integer.class);
        Integer backup = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables"
                + " WHERE table_schema = DATABASE() AND table_name = 'audit_log_backup'", Integer.class);
        if (live != null && live == 0 && backup != null && backup == 1) {
            jdbc.execute("RENAME TABLE audit_log_backup TO audit_log");
        } else if (live != null && live == 1 && backup != null && backup == 1) {
            jdbc.execute("DROP TABLE audit_log_backup");
        }
    }

    @Test
    void failedAuditRollsBackBusinessWriteAndLogsTraceId() {
        // 故障注入：审计表不可写（改名为备份表，INSERT 将失败）
        jdbc.execute("RENAME TABLE audit_log TO audit_log_backup");

        AuditUnavailableException ex = assertThrows(AuditUnavailableException.class,
                () -> userAdminService.updateRoles(9001L,
                        Arrays.asList("TEACHER", "AUDITOR"), 1L, "admin"));

        assertEquals("AUDIT_UNAVAILABLE", ex.errorCode().name());
        // 主操作必须整体回滚：角色授予 0 新增
        Integer grants = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = 9001", Integer.class);
        assertEquals(0, grants);

        // 告警日志必须带 traceId，页面上的参考编号能定位到日志
        boolean hasTrace = false;
        for (ILoggingEvent event : appender.list) {
            if (event.getFormattedMessage().contains("trace-audit-fail-0001")) {
                hasTrace = true;
                break;
            }
        }
        assertTrue(hasTrace, "审计失败告警未携带 traceId");
    }

    @Test
    void normalAuditLetsBusinessWriteThrough() {
        jdbc.execute("DROP TABLE IF EXISTS audit_log_backup");

        userAdminService.updateRoles(9001L, Arrays.asList("TEACHER"), 1L, "admin");

        Integer grants = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = 9001 AND status = 'ACTIVE'", Integer.class);
        assertEquals(1, grants);
        Integer auditRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE object_id = '9001' AND result = 'SUCCESS'", Integer.class);
        assertTrue(auditRows >= 1, "正常路径必须留下审计");
    }
}
