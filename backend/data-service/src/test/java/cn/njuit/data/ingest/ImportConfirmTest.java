package cn.njuit.data.ingest;

import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.DataServiceApplication;
import cn.njuit.data.application.ingest.ImportCommand;
import cn.njuit.data.application.ingest.ImportOutcome;
import cn.njuit.data.application.ingest.ImportRejectedException;
import cn.njuit.data.application.ingest.ImportRow;
import cn.njuit.data.application.ingest.IngestApplicationService;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * AC-01：导入提交/校验/确认入库——未授权整批拒绝、非法记录整批回滚、半批不入库、追溯字段齐全。
 *
 * <p>实现来源：T022。
 */
@SpringBootTest(classes = DataServiceApplication.class)
@Testcontainers
class ImportConfirmTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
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
    private IngestApplicationService service;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.execute("DELETE FROM import_overwrite_staging");
        jdbc.execute("DELETE FROM job_posting");
        jdbc.execute("DELETE FROM job");
        jdbc.execute("DELETE FROM enterprise");
        jdbc.execute("DELETE FROM import_batch");
        jdbc.execute("DELETE FROM data_source");
    }

    @Test
    void importsAuthorizedBatchAndWritesTraceability() {
        long sourceId = seedSource("SRC-AUTH", true, LocalDate.now().minusDays(10));
        ImportCommand command = new ImportCommand("SRC-AUTH", "jobs.csv", "hash-a", 77L, Arrays.asList(
                row(1, "南京甲科技有限公司", "Java开发工程师", "南京市", LocalDate.of(2024, 5, 1), 8000, 12000),
                row(2, "苏州乙软件有限公司", "前端开发工程师", "苏州市", LocalDate.of(2024, 5, 2), 9000, 13000)));

        ImportOutcome outcome = service.importBatch(command);

        assertThat(outcome.status()).isEqualTo("IMPORTED");
        assertThat(outcome.successRows()).isEqualTo(2);
        assertThat(outcome.failedRows()).isEqualTo(0);
        assertThat(outcome.batchId()).isPositive();

        Map<String, Object> batch = jdbc.queryForMap(
                "SELECT status, total_rows AS totalRows, success_rows AS successRows, source_id AS sourceId,"
                        + " file_hash AS fileHash FROM import_batch WHERE id = ?", outcome.batchId());
        assertThat(batch.get("status")).isEqualTo("IMPORTED");
        assertThat(((Number) batch.get("totalRows")).intValue()).isEqualTo(2);
        assertThat(((Number) batch.get("successRows")).intValue()).isEqualTo(2);
        assertThat(((Number) batch.get("sourceId")).longValue()).isEqualTo(sourceId);
        assertThat(batch.get("fileHash")).isEqualTo("hash-a");

        assertThat(count("enterprise")).isEqualTo(2);
        assertThat(count("job")).isEqualTo(2);
        assertThat(count("job_posting")).isEqualTo(2);

        Map<String, Object> posting = jdbc.queryForMap(
                "SELECT source_id AS sourceId, batch_id AS batchId, imported_by AS importedBy,"
                        + " imported_at AS importedAt, dedupe_key AS dedupeKey FROM job_posting ORDER BY id LIMIT 1");
        assertThat(((Number) posting.get("sourceId")).longValue()).isEqualTo(sourceId);
        assertThat(((Number) posting.get("batchId")).longValue()).isEqualTo(outcome.batchId());
        assertThat(((Number) posting.get("importedBy")).longValue()).isEqualTo(77L);
        assertThat(posting.get("importedAt")).isNotNull();
        assertThat((String) posting.get("dedupeKey")).hasSize(32);
    }

    @Test
    void rejectsUnauthorizedSourceWithoutPersistingAnything() {
        seedSource("SRC-UNAUTH", false, null);

        ImportRejectedException rejected = catchThrowableOfType(
                () -> service.importBatch(
                        new ImportCommand("SRC-UNAUTH", "jobs.csv", "hash-b", 77L,
                                Arrays.asList(row(1, "南京丙有限公司", "测试工程师", "南京市",
                                        LocalDate.of(2024, 6, 1), 7000, 9000)))),
                ImportRejectedException.class);

        assertThat(rejected).isNotNull();
        assertThat(rejected.errorCode()).isEqualTo(ErrorCode.SOURCE_NOT_AUTHORIZED);
        assertThat(count("import_batch")).isZero();
        assertThat(count("enterprise")).isZero();
        assertThat(count("job")).isZero();
        assertThat(count("job_posting")).isZero();
    }

    @Test
    void rollsBackWholeBatchWhenOneRowIsInvalid() {
        seedSource("SRC-AUTH", true, LocalDate.now().minusDays(10));
        ImportCommand command = new ImportCommand("SRC-AUTH", "jobs.csv", "hash-c", 77L, Arrays.asList(
                row(1, "南京丁有限公司", "运维工程师", "南京市", LocalDate.of(2024, 7, 1), 7000, 9000),
                row(2, "南京戊有限公司", "产品经理", "南京市", LocalDate.of(2024, 7, 2), 20000, 5000)));

        ImportRejectedException rejected = catchThrowableOfType(
                () -> service.importBatch(command), ImportRejectedException.class);

        assertThat(rejected).isNotNull();
        assertThat(rejected.errorCode()).isEqualTo(ErrorCode.INVALID_ARGUMENT);
        assertThat(count("import_batch")).isZero();
        assertThat(count("enterprise")).isZero();
        assertThat(count("job")).isZero();
        assertThat(count("job_posting")).isZero();
    }

    @Test
    void rejectsExpiredAuthorization() {
        seedSource("SRC-EXPIRED", true, LocalDate.now().minusDays(400));

        ImportRejectedException rejected = catchThrowableOfType(
                () -> service.importBatch(
                        new ImportCommand("SRC-EXPIRED", "jobs.csv", "hash-d", 77L,
                                Arrays.asList(row(1, "南京己有限公司", "算法工程师", "南京市",
                                        LocalDate.of(2024, 8, 1), 15000, 25000)))),
                ImportRejectedException.class);

        assertThat(rejected).isNotNull();
        assertThat(rejected.errorCode()).isEqualTo(ErrorCode.SOURCE_NOT_AUTHORIZED);
        assertThat(count("import_batch")).isZero();
    }

    private long seedSource(String code, boolean authorized, LocalDate authorizationDate) {
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                        + " authorization_date, status, compliance_note)"
                        + " VALUES (?, ?, 'PLATFORM_PUBLIC', ?, ?, 'ACTIVE', '仅用于公开岗位信息')",
                code, code + "-来源", Boolean.valueOf(authorized),
                authorizationDate == null ? null : java.sql.Date.valueOf(authorizationDate));
        return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = ?", Long.class, code);
    }

    private ImportRow row(int no, String enterprise, String job, String city, LocalDate publishDate,
                          Integer salaryMin, Integer salaryMax) {
        return new ImportRow(no, enterprise, job, "江苏省", city, publishDate, "岗位职责描述", salaryMin, salaryMax);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }
}
