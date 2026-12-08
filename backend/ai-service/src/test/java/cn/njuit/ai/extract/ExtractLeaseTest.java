package cn.njuit.ai.extract;

import cn.njuit.ai.AiServiceApplication;
import cn.njuit.ai.application.extract.ExtractTaskService;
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
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 抽取任务租约（D-09）：领取写租约、心跳续租、过期回收后可被其他 Worker 领取。
 *
 * <p>实现来源：T079。
 */
@SpringBootTest(classes = AiServiceApplication.class)
@Testcontainers
class ExtractLeaseTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("ai_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("app.db.data-schema", () -> "");
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ExtractTaskService extractTaskService;

    @BeforeEach
    void migrateAndClean() {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("filesystem:../data-service/src/main/resources/db/migration",
                        "filesystem:src/main/resources/db/migration")
                .baselineOnMigrate(true)
                .load()
                .migrate();
        jdbc.update("DELETE FROM extract_result");
        jdbc.update("DELETE FROM extract_task");
        jdbc.update("DELETE FROM job_skill");
        jdbc.update("DELETE FROM skill_alias");
        jdbc.update("DELETE FROM skill");
        jdbc.update("DELETE FROM job_posting");
        jdbc.update("DELETE FROM job");
        jdbc.update("DELETE FROM enterprise");
        jdbc.update("DELETE FROM data_source");
    }

    @Test
    void claimWritesLeaseWorkerAndHeartbeat() {
        long jobId = seedJob();
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);

        Long claimed = extractTaskService.claimNext("worker-a", 300);

        assertEquals(Long.valueOf(taskId), claimed);
        assertEquals("worker-a", jdbc.queryForObject(
                "SELECT worker_id FROM extract_task WHERE id = ?", String.class, taskId));
        assertNotNull(jdbc.queryForObject(
                "SELECT lease_until FROM extract_task WHERE id = ?", java.sql.Timestamp.class, taskId),
                "领取后应有租约到期时间");
        assertNotNull(jdbc.queryForObject(
                "SELECT heartbeat_at FROM extract_task WHERE id = ?", java.sql.Timestamp.class, taskId),
                "领取应视作一次心跳");
    }

    @Test
    void heartbeatOnlyRenewsForLeaseOwner() {
        long jobId = seedJob();
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext("worker-a", 300);

        assertTrue(extractTaskService.heartbeat(taskId, "worker-a", 600), "持有者应能续租");
        assertFalse(extractTaskService.heartbeat(taskId, "worker-b", 600), "非持有者不得续租");
    }

    @Test
    void expiredLeaseIsReclaimedAndClaimableByAnotherWorker() {
        long jobId = seedJob();
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext("worker-a", 300);

        // 模拟 Worker 崩溃：租约已过期
        jdbc.update("UPDATE extract_task SET lease_until = DATE_SUB(NOW(3), INTERVAL 1 SECOND) WHERE id = ?",
                Long.valueOf(taskId));

        assertEquals(1, extractTaskService.reclaimExpired(), "过期租约应被回收");
        assertEquals("QUEUED", jdbc.queryForObject(
                "SELECT status FROM extract_task WHERE id = ?", String.class, taskId));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT failed_count FROM extract_task WHERE id = ?", Integer.class, taskId),
                "回收应累计一次失败");

        Long reclaimed = extractTaskService.claimNext("worker-b", 300);
        assertEquals(Long.valueOf(taskId), reclaimed, "回收后的任务应能被新 Worker 领取");
        assertEquals("worker-b", jdbc.queryForObject(
                "SELECT worker_id FROM extract_task WHERE id = ?", String.class, taskId));
    }

    private long seedJob() {
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status, compliance_note) VALUES ('LEASE-SRC','租约测试源','PLATFORM_PUBLIC',1,"
                + " CURRENT_DATE, 'ACTIVE', '测试')");
        Long sourceId = jdbc.queryForObject(
                "SELECT id FROM data_source WHERE source_code = 'LEASE-SRC'", Long.class);
        jdbc.update("INSERT INTO enterprise (enterprise_name, name_norm, region_province, region_city,"
                        + " source_id, imported_at, imported_by) VALUES ('租约企业','租约企业','江苏','南京',?, NOW(3), 1)",
                sourceId);
        Long enterpriseId = jdbc.queryForObject(
                "SELECT id FROM enterprise WHERE enterprise_name = '租约企业'", Long.class);
        jdbc.update("INSERT INTO job (job_name, job_name_norm, enterprise_id, region_province, region_city,"
                        + " description, source_id, imported_at, imported_by)"
                        + " VALUES ('Java开发','java开发',?, '江苏','南京','熟悉 Java 与 MySQL', ?, NOW(3), 1)",
                enterpriseId, sourceId);
        return jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class).longValue();
    }
}
