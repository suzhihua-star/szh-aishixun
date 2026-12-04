package cn.njuit.data.trace;

import cn.njuit.data.application.ingest.ImportCommand;
import cn.njuit.data.application.ingest.ImportOutcome;
import cn.njuit.data.application.ingest.ImportRow;
import cn.njuit.data.application.ingest.IngestApplicationService;
import cn.njuit.data.application.ingest.OverwriteReviewService;
import cn.njuit.data.application.masterdata.PostingQueryService;
import cn.njuit.data.application.masterdata.PostingSummary;
import cn.njuit.data.application.trace.PostingTrace;
import cn.njuit.data.application.trace.PostingTraceService;
import cn.njuit.data.application.trace.PostingVersion;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 单条溯源查询与覆盖留痕的集成测试（AC-05、AC-06）。
 *
 * <p>实现来源：T024。
 */
@SpringBootTest(classes = cn.njuit.data.DataServiceApplication.class)
@Testcontainers
class TraceAndVersionTest {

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
    private IngestApplicationService service;

    @Autowired
    private PostingTraceService traceService;

    @Autowired
    private PostingQueryService postingQueryService;

    @Autowired
    private OverwriteReviewService overwriteReviewService;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM import_overwrite_staging");
        jdbc.update("DELETE FROM record_version");
        jdbc.update("DELETE FROM job_posting");
        jdbc.update("DELETE FROM job");
        jdbc.update("DELETE FROM enterprise");
        jdbc.update("DELETE FROM import_batch");
        jdbc.update("DELETE FROM data_source");
    }

    @Test
    void traceReturnsSourceBatchAndOperator() {
        long sourceId = seedSource("ZHAOPIN", true);
        service.importBatch(command("ZHAOPIN", 77L, row(1, "京北方", "Java开发工程师",
                "江苏省", "南京市", LocalDate.of(2024, 3, 28), 8000, 12000)));

        long postingId = jdbc.queryForObject("SELECT id FROM job_posting", Long.class);
        PostingTrace trace = traceService.trace(postingId);

        assertEquals("ZHAOPIN", trace.sourceCode());
        assertEquals("智联招聘", trace.sourceName());
        assertEquals(Long.valueOf(sourceId), trace.sourceId());
        assertNotNull(trace.batchId());
        assertTrue(trace.batchNo().startsWith("IMP"));
        assertEquals(Long.valueOf(77L), trace.importedBy());
        assertNotNull(trace.importedAt());
        assertTrue(trace.versions().isEmpty(), "首次入库不应产生历史版本");
    }

    @Test
    void overwriteSnapshotsOldVersionAndUpdatesCurrentRow() {
        seedSource("ZHAOPIN", true);
        service.importBatch(command("ZHAOPIN", 77L, row(1, "京北方", "Java开发工程师",
                "江苏省", "南京市", LocalDate.of(2024, 3, 28), 8000, 12000)));
        long postingId = jdbc.queryForObject("SELECT id FROM job_posting", Long.class);

        ImportOutcome second = service.importBatch(command("ZHAOPIN", 88L, row(1, "京北方", "Java开发工程师",
                "江苏省", "南京市", LocalDate.of(2024, 3, 28), 9000, 14000)));

        overwriteReviewService.apply(second.batchId(), true, 88L);

        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT success_rows FROM import_batch WHERE id = ?", Integer.class,
                Long.valueOf(second.batchId())), "复核通过后批次记录生效行数");
        assertEquals(1, count("job_posting"), "同一指纹应覆盖而非新增行");
        Integer salaryMin = jdbc.queryForObject(
                "SELECT salary_min FROM job_posting WHERE id = ?", Integer.class, postingId);
        assertEquals(Integer.valueOf(9000), salaryMin);

        PostingTrace trace = traceService.trace(postingId);
        assertEquals(1, trace.versions().size());
        PostingVersion version = trace.versions().get(0);
        assertEquals(Integer.valueOf(1), version.versionNo());
        assertEquals("UPDATE", version.changeType());
        assertEquals(Long.valueOf(88L), version.operatorId());
        assertTrue(version.changedFields().contains("salary_min"));
        assertTrue(version.changedFields().contains("salary_max"));

        JsonNode snapshot = readJson(version.snapshot());
        assertEquals(8000, snapshot.path("salary_min").asInt(), "快照保存覆盖前的旧值");
        assertEquals(12000, snapshot.path("salary_max").asInt());
        assertEquals(77, snapshot.path("imported_by").asInt(), "快照保留旧操作人");
    }

    @Test
    void traceListsHistoryAndCurrentValuesAfterMultipleOverwrites() {
        seedSource("ZHAOPIN", true);
        for (int i = 0; i < 3; i++) {
            ImportOutcome outcome = service.importBatch(command("ZHAOPIN", 70L + i, row(1, "京北方", "Java开发工程师",
                    "江苏省", "南京市", LocalDate.of(2024, 3, 28), 8000 + i * 1000, 12000 + i * 1000)));
            if ("REVIEWING".equals(outcome.status())) {
                overwriteReviewService.apply(outcome.batchId(), true, 88L);
            }
        }
        long postingId = jdbc.queryForObject("SELECT id FROM job_posting", Long.class);
        PostingTrace trace = traceService.trace(postingId);

        assertEquals(2, trace.versions().size(), "覆盖两次应保留两条历史");
        assertEquals(Integer.valueOf(10000), trace.salaryMin(), "当前行为最后一次写入值");
        assertEquals(Integer.valueOf(14000), trace.salaryMax());
        assertEquals(Integer.valueOf(2), trace.versions().get(0).versionNo());
        assertEquals(Integer.valueOf(1), trace.versions().get(1).versionNo());
    }

    @Test
    void traceRejectsUnknownPosting() {
        assertThrows(IllegalArgumentException.class, () -> traceService.trace(999999L));
    }

    @Test
    void masterDataListShowsPostingsWithSourceAndBatch() {
        seedSource("ZLIST", true);
        service.importBatch(command("ZLIST", 91L, row(1, "ACME", "JavaDev", "JS", "NJ",
                LocalDate.of(2024, 3, 28), 8000, 12000)));

        List<PostingSummary> rows = postingQueryService.list("ACME", 20);

        assertEquals(1, rows.size());
        assertEquals("ACME", rows.get(0).getEnterpriseName());
        assertEquals("JavaDev", rows.get(0).getJobName());
        assertNotNull(rows.get(0).getSourceCode());
        assertNotNull(rows.get(0).getBatchNo());
    }

    private long seedSource(String code, boolean authorized) {
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                        + " authorization_date, status, compliance_note)"
                        + " VALUES (?, '智联招聘', 'PLATFORM_PUBLIC', ?, CURRENT_DATE, 'ACTIVE', '公开信息')",
                code, Boolean.valueOf(authorized));
        return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = ?", Long.class, code);
    }

    private ImportRow row(int no, String enterprise, String job, String province, String city,
                          LocalDate publishDate, Integer salaryMin, Integer salaryMax) {
        return new ImportRow(no, enterprise, job, province, city, publishDate,
                "岗位职责与技能要求描述", salaryMin, salaryMax);
    }

    private ImportCommand command(String sourceCode, long operatorId, ImportRow row) {
        List<ImportRow> rows = Arrays.asList(row);
        return new ImportCommand(sourceCode, "zhilian-2024.xlsx", "hash-" + operatorId, operatorId, rows);
    }

    private int count(String table) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return value == null ? 0 : value;
    }

    private JsonNode readJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException("快照不是合法 JSON：" + json, ex);
        }
    }
}
