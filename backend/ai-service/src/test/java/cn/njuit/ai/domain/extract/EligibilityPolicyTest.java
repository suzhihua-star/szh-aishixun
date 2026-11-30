package cn.njuit.ai.domain.extract;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-07][AC-09][T014]
 */
class EligibilityPolicyTest {

    private final EligibilityPolicy policy = new EligibilityPolicy(0.80);

    @Test
    @DisplayName("关键字段未人工复核不得生效")
    void keyFieldWithoutReviewStaysPending() {
        EligibilityDecision decision = policy.decide(RiskLevel.KEY, 0.99, "qwen-extract-1.0", false);

        assertFalse(decision.eligible());
        assertEquals(ExtractionReviewStatus.PENDING, decision.reviewStatus());
    }

    @Test
    @DisplayName("关键字段人工复核通过后生效")
    void keyFieldApprovedByHumanBecomesEligible() {
        EligibilityDecision decision = policy.decide(RiskLevel.KEY, 0.40, "qwen-extract-1.0", true);

        assertTrue(decision.eligible());
        assertEquals(ExtractionReviewStatus.APPROVED, decision.reviewStatus());
    }

    @Test
    @DisplayName("低风险字段达到阈值直接生效并记录置信度与模型版本")
    void lowRiskAtThresholdAutoApproves() {
        EligibilityDecision decision = policy.decide(RiskLevel.LOW, 0.80, "qwen-extract-1.0", false);

        assertTrue(decision.eligible());
        assertEquals(ExtractionReviewStatus.AUTO_APPROVED, decision.reviewStatus());
        assertEquals(0.80, decision.recordedConfidence(), 1e-9);
        assertEquals("qwen-extract-1.0", decision.recordedModelVersion());
    }

    @Test
    @DisplayName("低风险字段低于阈值保持待复核")
    void lowRiskBelowThresholdStaysPending() {
        EligibilityDecision decision = policy.decide(RiskLevel.LOW, 0.79, "qwen-extract-1.0", false);

        assertFalse(decision.eligible());
        assertEquals(ExtractionReviewStatus.PENDING, decision.reviewStatus());
    }

    @Test
    @DisplayName("缺少模型版本时即使置信度达标也不自动生效")
    void lowRiskWithoutModelVersionStaysPending() {
        EligibilityDecision decision = policy.decide(RiskLevel.LOW, 0.95, "  ", false);

        assertFalse(decision.eligible());
        assertEquals(ExtractionReviewStatus.PENDING, decision.reviewStatus());
    }
}
