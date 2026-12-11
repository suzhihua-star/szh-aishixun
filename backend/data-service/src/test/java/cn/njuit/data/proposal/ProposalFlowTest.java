package cn.njuit.data.proposal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import cn.njuit.data.DataServiceApplication;
import cn.njuit.data.application.proposal.ForecastLookupClient;
import cn.njuit.data.application.proposal.ProjectUpdateCommand;
import cn.njuit.data.application.proposal.ProposalService;
import cn.njuit.data.application.proposal.ProposalView;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 年度建议生成、评审与依据链还原（AC-18）。
 *
 * <p>实现来源：T039。
 */
@SpringBootTest(classes = DataServiceApplication.class)
@Testcontainers
class ProposalFlowTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("proposal_db")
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
    private ProposalService proposalService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @MockBean
    private ForecastLookupClient forecastLookupClient;

    @BeforeEach
    void migrateAndClean() {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("filesystem:src/main/resources/db/migration",
                        "filesystem:../ai-service/src/main/resources/db/migration")
                .baselineOnMigrate(true)
                .load()
                .migrate();
        jdbc.update("DELETE FROM proposal_review");
        jdbc.update("DELETE FROM proposal_evidence");
        jdbc.update("DELETE FROM project_item");
        jdbc.update("DELETE FROM adjustment_proposal");
        jdbc.update("DELETE FROM forecast_result");
        jdbc.update("DELETE FROM forecast_input_series");
        jdbc.update("DELETE FROM forecast_snapshot");
        jdbc.update("DELETE FROM forecast_model");
        jdbc.update("DELETE FROM stat_result");
        jdbc.update("DELETE FROM stat_snapshot");
        seedEvidenceSources();
        Long forecastId = jdbc.queryForObject("SELECT MAX(id) FROM forecast_result", Long.class);
        when(forecastLookupClient.latestPublishedId()).thenReturn(forecastId);
    }

    private void seedEvidenceSources() {
        jdbc.update("INSERT INTO stat_snapshot (snapshot_no, metric_code, scope, window_start, window_end,"
                + " caliber_note, source_batch_ids, status, built_at, operator_id)"
                + " VALUES ('STAT-1', 'SKILL_HEAT', '{\"regionCode\":\"320100\"}', '2024-01-01', '2024-06-30',"
                + " '技能热度：可统计记录计数', '[1]', 'READY', CURRENT_TIMESTAMP(3), 1)");
        jdbc.update("INSERT INTO forecast_model (model_code, model_name, version, algorithm, status, created_by)"
                + " VALUES ('LINEAR', '线性趋势基线', 'v1', 'OLS', 'ACTIVE', 1)");
        Long modelId = jdbc.queryForObject("SELECT id FROM forecast_model ORDER BY id DESC LIMIT 1", Long.class);
        jdbc.update("INSERT INTO forecast_snapshot (snapshot_no, model_id, scope, horizon_years, data_cutoff_date,"
                + " source_batch_ids, row_count, snapshot_hash, status, created_by)"
                + " VALUES ('FS-1', ?, '{\"regionCode\":\"320100\"}', 2, '2024-06-30', '[1]', 36,"
                + " REPEAT('a', 64), 'FROZEN', 1)", modelId);
        Long snapshotId = jdbc.queryForObject(
                "SELECT id FROM forecast_snapshot ORDER BY id DESC LIMIT 1", Long.class);
        jdbc.update("INSERT INTO forecast_result (snapshot_id, entity_type, entity_id, region_code, forecast_year,"
                + " value, lower_bound, upper_bound, method_note, status)"
                + " VALUES (?, 'SKILL', 2, '320100', 2025, 120, 100, 140, '线性趋势 + 1.96σ', 'PUBLISHED')",
                snapshotId);
    }

    @Test
    void generateAnnualProducesFourProposalsWithRestorableEvidence() {
        List<ProposalView> views = proposalService.generateAnnual("2024-2025", 7L);

        assertTrue(views.size() >= 4, "年度建议至少 4 项");
        for (ProposalView view : views) {
            assertNotNull(view.getProposalNo());
            Map<String, Integer> byType = proposalService.evidenceCountByType(view.getId());
            int total = byType.values().stream().mapToInt(Integer::intValue).sum();
            assertTrue(total >= 1, "每项建议必须有依据：" + view.getTitle());
        }
        Long firstId = views.get(0).getId();
        List<Map<String, Object>> evidence = proposalService.evidence(firstId);
        assertTrue(evidence.stream().anyMatch(e -> e.get("statSnapshotId") != null
                        || e.get("forecastResultId") != null),
                "依据可还原到统计或预测");
        Long projectProposalId = null;
        for (ProposalView view : views) {
            if ("ADD_PROJECT".equals(view.getProposalType())) {
                projectProposalId = view.getId();
            }
        }
        assertNotNull(projectProposalId, "应含项目清单类建议");
        assertTrue(proposalService.projects(projectProposalId).size() >= 1, "配套项目清单非空");
    }

    @Test
    void generateAnnualIsIdempotentForSameYear() {
        List<ProposalView> first = proposalService.generateAnnual("2024-2025", 7L);
        List<ProposalView> second = proposalService.generateAnnual("2024-2025", 7L);

        assertEquals(4, first.size());
        assertEquals(4, second.size());
        assertEquals(first.get(0).getId(), second.get(0).getId());
        assertEquals(4, jdbc.queryForObject(
                "SELECT COUNT(*) FROM adjustment_proposal WHERE academic_year = '2024-2025'", Integer.class));
    }

    @Test
    void updateProjectStoresOwnerDueDateAndStatus() {
        List<ProposalView> views = proposalService.generateAnnual("2024-2025", 7L);
        ProposalView projectProposal = views.stream()
                .filter(view -> "ADD_PROJECT".equals(view.getProposalType()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少项目类建议"));
        Map<String, Object> project = proposalService.projects(projectProposal.getId()).get(0);
        long projectId = ((Number) project.get("id")).longValue();

        ProjectUpdateCommand command = new ProjectUpdateCommand();
        command.setItemName("产业数据看板（2026 版）");
        command.setDescription("补充企业真实数据");
        command.setDeliverable("看板原型 + 案例包");
        command.setOwnerId(9L);
        command.setDueDate("2026-12-31");
        command.setStatus("IN_PROGRESS");
        proposalService.updateProject(projectProposal.getId(), projectId, command);

        Map<String, Object> updated = proposalService.projects(projectProposal.getId()).get(0);
        assertEquals("产业数据看板（2026 版）", updated.get("itemName"));
        assertEquals("IN_PROGRESS", updated.get("status"));
        assertEquals("2026-12-31", String.valueOf(updated.get("dueDate")));
        assertEquals(9L, ((Number) updated.get("ownerId")).longValue());

        assertThrows(IllegalArgumentException.class,
                () -> proposalService.updateProject(projectProposal.getId() + 1, projectId, command));
    }

    @Test
    void reviewStateMachineRejectsSkippedAndRepeatedSteps() {
        ProposalView draft = proposalService.generateAnnual("2024-2025", 7L).get(0);

        assertThrows(IllegalStateException.class,
                () -> proposalService.review(draft.getId(), 9L, "APPROVE", "越级"));
        assertEquals("DRAFT", proposalService.get(draft.getId()).getReviewStatus());

        proposalService.submit(draft.getId());
        proposalService.review(draft.getId(), 9L, "APPROVE", "同意");
        assertEquals("APPROVED", proposalService.get(draft.getId()).getReviewStatus());

        assertThrows(IllegalStateException.class,
                () -> proposalService.review(draft.getId(), 8L, "REJECT", "重复评审"));
        Integer rounds = jdbc.queryForObject(
                "SELECT COUNT(*) FROM proposal_review WHERE proposal_id = ?", Integer.class, draft.getId());
        assertEquals(1, rounds.intValue(), "重复评审不得落库");
    }

    @Test
    void concurrentReviewSecondUpdateLoses() {
        ProposalView draft = proposalService.generateAnnual("2024-2025", 7L).get(0);
        proposalService.submit(draft.getId());
        proposalService.review(draft.getId(), 9L, "APPROVE", "同意");

        assertThrows(IllegalStateException.class,
                () -> proposalService.review(draft.getId(), 10L, "REJECT", "并发裁决"));
        Integer reviews = jdbc.queryForObject(
                "SELECT COUNT(*) FROM proposal_review WHERE proposal_id = ?", Integer.class, draft.getId());
        assertEquals(1, reviews.intValue());
    }

    @Test
    void evidenceChainKeepsSnapshotAndForecastLinks() {
        List<ProposalView> views = proposalService.generateAnnual("2024-2025", 7L);
        boolean hasStat = false;
        boolean hasForecast = false;
        for (ProposalView view : views) {
            for (Map<String, Object> row : proposalService.evidence(view.getId())) {
                if (row.get("statSnapshotId") != null) {
                    hasStat = true;
                    assertEquals("READY", jdbc.queryForObject(
                            "SELECT status FROM stat_snapshot WHERE id = ?", String.class,
                            ((Number) row.get("statSnapshotId")).longValue()));
                }
                if (row.get("forecastResultId") != null) {
                    hasForecast = true;
                    assertEquals("PUBLISHED", jdbc.queryForObject(
                            "SELECT status FROM forecast_result WHERE id = ?", String.class,
                            ((Number) row.get("forecastResultId")).longValue()));
                }
            }
        }
        assertTrue(hasStat, "建议需引用统计快照");
        assertTrue(hasForecast, "建议需引用预测结果");
    }
}
