package cn.njuit.ai.domain.extract;

/**
 * 抽取结果生效策略（INV-04）：
 * 人工复核通过即生效；关键字段未复核一律不生效；低风险字段达到阈值且带模型版本可自动生效。
 *
 * <p>实现来源：T015。
 */
public final class EligibilityPolicy {

    private final double confidenceThreshold;

    public EligibilityPolicy(double confidenceThreshold) {
        if (confidenceThreshold < 0 || confidenceThreshold > 1) {
            throw new IllegalArgumentException("置信度阈值必须在 [0,1]，实际 " + confidenceThreshold);
        }
        this.confidenceThreshold = confidenceThreshold;
    }

    public EligibilityDecision decide(RiskLevel risk, Double confidence, String modelVersion,
                                      boolean manuallyApproved) {
        if (manuallyApproved) {
            return new EligibilityDecision(true, ExtractionReviewStatus.APPROVED, confidence, modelVersion);
        }
        if (risk == RiskLevel.LOW && confidence != null && confidence >= confidenceThreshold
                && modelVersion != null && !modelVersion.trim().isEmpty()) {
            return new EligibilityDecision(true, ExtractionReviewStatus.AUTO_APPROVED, confidence, modelVersion);
        }
        return new EligibilityDecision(false, ExtractionReviewStatus.PENDING, confidence, modelVersion);
    }

    public double confidenceThreshold() {
        return confidenceThreshold;
    }
}
