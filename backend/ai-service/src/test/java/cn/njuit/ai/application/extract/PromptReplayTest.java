package cn.njuit.ai.application.extract;

import cn.njuit.ai.AiServiceApplication;
import cn.njuit.ai.infrastructure.prompt.PromptRegistry;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提示词版本解析与按版本重放（AC-26）。
 *
 * <p>实现来源：T073。
 */
@SpringBootTest(classes = AiServiceApplication.class)
@Testcontainers
class PromptReplayTest {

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

    @Autowired
    private PromptReplayService replayService;

    @Autowired
    private PromptRegistry promptRegistry;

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
    void currentVersionIsResolvableAndStamped() {
        assertEquals("1.1.0", promptRegistry.currentVersion("job-skill-extract"),
                "AC-26：注册表中的当前版本应可解析");
        PromptRegistry.PromptRef ref = promptRegistry.resolve("job-skill-extract", "1.1.0");
        assertEquals("job-skill-extract@1.1.0", ref.stamp());
        assertTrue(ref.getBodyRef().contains("ai-business-prompts"),
                "正文统一在 docs/prompts/ai-business-prompts.md 维护");
    }

    @Test
    void missingOrUnknownVersionIsRejected() {
        IllegalArgumentException blank = assertThrows(IllegalArgumentException.class,
                () -> promptRegistry.resolve("job-skill-extract", " "));
        assertTrue(blank.getMessage().contains("PROMPT_VERSION_REQUIRED"), blank.getMessage());

        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
                () -> promptRegistry.resolve("job-skill-extract", "9.9.9"));
        assertTrue(unknown.getMessage().contains("PROMPT_VERSION_UNKNOWN"), unknown.getMessage());
    }

    @Test
    void resultRecordsPromptVersionAndReplays() {
        long jobId = seedJob();
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();

        long resultId = extractTaskService.recordResult(taskId, jobId, null, "熟悉 Java 与 Spring",
                null, "TECH", Double.valueOf(0.9), "KEY", "extract-v1", 1L,
                "job-skill-extract@1.0.0", "hash-abc");

        assertEquals("job-skill-extract@1.0.0", jdbc.queryForObject(
                "SELECT prompt_version FROM extract_result WHERE id = ?", String.class, resultId));
        assertEquals("hash-abc", jdbc.queryForObject(
                "SELECT input_hash FROM extract_result WHERE id = ?", String.class, resultId));

        List<PromptReplayService.ReplayRow> rows =
                replayService.replay("job-skill-extract@1.0.0", "extract-v1", "hash-abc");
        assertEquals(1, rows.size(), "AC-26：同一版本与输入指纹应能复现结果");
        assertEquals("熟悉 Java 与 Spring", rows.get(0).getCandidateText());
    }

    @Test
    void replayIsIsolatedByPromptVersion() {
        long jobId = seedJob();
        long taskId = extractTaskService.enqueue(Arrays.asList(Long.valueOf(jobId)), "extract-v1", 1L);
        extractTaskService.claimNext();

        extractTaskService.recordResult(taskId, jobId, null, "旧版本结果", null, "TECH",
                Double.valueOf(0.8), "KEY", "extract-v1", 1L, "job-skill-extract@1.0.0", "same-hash");
        extractTaskService.recordResult(taskId, jobId, null, "新版本结果", null, "TECH",
                Double.valueOf(0.8), "KEY", "extract-v1", 1L, "job-skill-extract@1.1.0", "same-hash");

        List<PromptReplayService.ReplayRow> oldRows =
                replayService.replay("job-skill-extract@1.0.0", "extract-v1", "same-hash");
        List<PromptReplayService.ReplayRow> newRows =
                replayService.replay("job-skill-extract@1.1.0", "extract-v1", "same-hash");

        assertEquals(1, oldRows.size());
        assertEquals("旧版本结果", oldRows.get(0).getCandidateText());
        assertEquals(1, newRows.size());
        assertEquals("新版本结果", newRows.get(0).getCandidateText());
        assertTrue(replayService.replay("job-skill-extract@1.0.0", "extract-v1", "no-such-hash").isEmpty());
    }

    // ---- helpers ----

    private long seedSource() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM data_source WHERE source_code = 'SEED'",
                Integer.class);
        if (count != null && count.intValue() > 0) {
            return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
        }
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status) VALUES ('SEED', '种子来源', 'MANUAL', 1, CURRENT_DATE, 'ACTIVE')");
        return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
    }

    private long seedJob() {
        long sourceId = seedSource();
        jdbc.update("INSERT INTO enterprise (enterprise_name, region_province, region_city, source_id,"
                + " imported_at, imported_by, name_norm, data_status)"
                + " VALUES ('示例企业', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, '示例企业', 'ACTIVE')",
                sourceId);
        long enterpriseId = jdbc.queryForObject(
                "SELECT id FROM enterprise WHERE enterprise_name = '示例企业'", Long.class);
        jdbc.update("INSERT INTO job (enterprise_id, job_name, job_name_norm, region_province, region_city,"
                + " source_id, imported_at, imported_by, data_status)"
                + " VALUES (?, 'Java开发', 'java开发', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                enterpriseId, sourceId);
        return jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class);
    }
}
