package cn.njuit.data.ingest;

import cn.njuit.data.application.ingest.ImportCommand;
import cn.njuit.data.application.ingest.ImportOutcome;
import cn.njuit.data.application.ingest.ImportRow;
import cn.njuit.data.application.ingest.IngestApplicationService;
import cn.njuit.data.application.ingest.OverwriteReviewService;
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

import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 覆盖导入复核的集成测试（AC-25 / INV-10）。
 *
 * <p>实现来源：T071、T072。覆盖批次在复核通过前只写暂存，原数据不变；
 * 通过后生效并留版本，驳回则终止。</p>
 */
@SpringBootTest(classes = cn.njuit.data.DataServiceApplication.class)
@Testcontainers
class OverwriteReviewTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("data_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private IngestApplicationService ingestService;

    @Autowired
    private OverwriteReviewService reviewService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM import_overwrite_staging");
        jdbc.update("DELETE FROM record_version");
        jdbc.update("DELETE FROM job_posting");
        jdbc.update("DELETE FROM job");
        jdbc.update("DELETE FROM enterprise");
        jdbc.update("DELETE FROM import_batch");
        jdbc.update("DELETE FROM data_source");
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status, compliance_note)"
                + " VALUES ('ZLIST','智联公开招聘','PLATFORM_PUBLIC',1,CURRENT_DATE,'ACTIVE','公开渠道')");
    }

    @Test
    void pendingOverwriteDoesNotChangeOriginalRow() {
        ImportOutcome first = ingestService.importBatch(firstVersion(8000));
        assertEquals("IMPORTED", first.status());

        ImportOutcome second = ingestService.importBatch(secondVersion("h-2", 9000));
        assertEquals("REVIEWING", second.status());

        // 复核前原数据保持不变（INV-10）。
        assertEquals(Integer.valueOf(8000), salaryMin());
        assertEquals("REVIEWING", batchStatus(second.batchId()));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_overwrite_staging WHERE batch_id = ? AND status = 'PENDING'",
                Integer.class, Long.valueOf(second.batchId())));
    }

    @Test
    void approvedOverwriteAppliesAndKeepsVersion() {
        ingestService.importBatch(firstVersion(8000));
        ImportOutcome second = ingestService.importBatch(secondVersion("h-2", 9000));

        OverwriteReviewService.OverwriteApplyOutcome outcome =
                reviewService.apply(second.batchId(), true, 9L);

        assertTrue(outcome.isApproved());
        assertEquals(Integer.valueOf(9000), salaryMin());
        assertEquals("IMPORTED", batchStatus(second.batchId()));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM record_version WHERE entity_type = 'POSTING' AND change_type = 'UPDATE'",
                Integer.class));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_overwrite_staging WHERE batch_id = ? AND status = 'PENDING'",
                Integer.class, Long.valueOf(second.batchId())));
    }

    @Test
    void rejectedOverwriteTerminatesWithoutChangingData() {
        ingestService.importBatch(firstVersion(8000));
        ImportOutcome second = ingestService.importBatch(secondVersion("h-2", 7000));

        OverwriteReviewService.OverwriteApplyOutcome outcome =
                reviewService.apply(second.batchId(), false, 9L);

        assertFalse(outcome.isApproved());
        assertEquals(Integer.valueOf(8000), salaryMin());
        assertEquals("REJECTED", batchStatus(second.batchId()));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM record_version", Integer.class));
    }

    private ImportCommand firstVersion(int salary) {
        return new ImportCommand("ZLIST", "v1.csv", "h-1", 7L,
                Arrays.asList(new ImportRow(1, "南京云开软件", "Java开发工程师", "江苏", "南京",
                        LocalDate.of(2024, 5, 10), "负责服务端开发", Integer.valueOf(salary),
                        Integer.valueOf(salary + 4000))));
    }

    private ImportCommand secondVersion(String hash, int salary) {
        return new ImportCommand("ZLIST", "v2.csv", hash, 7L,
                Arrays.asList(new ImportRow(1, "南京云开软件", "Java开发工程师", "江苏", "南京",
                        LocalDate.of(2024, 5, 10), "负责服务端开发", Integer.valueOf(salary),
                        Integer.valueOf(salary + 4000))));
    }

    private Integer salaryMin() {
        return jdbc.queryForObject("SELECT salary_min FROM job_posting LIMIT 1", Integer.class);
    }

    private String batchStatus(long batchId) {
        return jdbc.queryForObject("SELECT status FROM import_batch WHERE id = ?", String.class,
                Long.valueOf(batchId));
    }
}
