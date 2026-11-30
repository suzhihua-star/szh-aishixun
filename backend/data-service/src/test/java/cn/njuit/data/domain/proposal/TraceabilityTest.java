package cn.njuit.data.domain.proposal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-15][AC-18][T018]
 */
class TraceabilityTest {

    private final ProposalTraceabilityChecker checker = new ProposalTraceabilityChecker();

    private Proposal proposal(long id, String title, List<EvidenceRef> evidence) {
        return new Proposal(id, title, evidence);
    }

    private EvidenceRef evidence() {
        return new EvidenceRef(EvidenceType.FORECAST_RESULT, 100L);
    }

    @Test
    @DisplayName("建议没有依据链时不得发布")
    void proposalWithoutEvidenceIsRejected() {
        ProposalCheckResult result = checker.check(proposal(1L, "新增云原生课程", Collections.emptyList()));

        assertFalse(result.ok());
        assertTrue(result.violations().contains("EVIDENCE_MISSING"));
    }

    @Test
    @DisplayName("年度建议少于 4 项时拒绝发布")
    void annualBatchRequiresAtLeastFour() {
        AnnualCheckResult result = checker.checkAnnualBatch(Arrays.asList(
                proposal(1L, "建议一", Collections.singletonList(evidence())),
                proposal(2L, "建议二", Collections.singletonList(evidence())),
                proposal(3L, "建议三", Collections.singletonList(evidence()))));

        assertFalse(result.ok());
        assertTrue(result.violations().contains("ANNUAL_MIN_FOUR"));
    }

    @Test
    @DisplayName("4 项且每项可追溯到数据与预测时通过")
    void annualBatchWithEvidencePasses() {
        AnnualCheckResult result = checker.checkAnnualBatch(Arrays.asList(
                proposal(1L, "建议一", Collections.singletonList(evidence())),
                proposal(2L, "建议二", Collections.singletonList(evidence())),
                proposal(3L, "建议三", Collections.singletonList(evidence())),
                proposal(4L, "建议四", Collections.singletonList(evidence()))));

        assertTrue(result.ok(), () -> "unexpected violations: " + result.violations());
        assertTrue(result.violations().isEmpty());
    }
}
