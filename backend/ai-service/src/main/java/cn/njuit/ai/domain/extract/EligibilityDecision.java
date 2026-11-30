package cn.njuit.ai.domain.extract;

/**
 * 抽取字段的生效结论。
 *
 * <p>实现来源：T016。
 */
public final class EligibilityDecision {

    private final boolean eligible;
    private final ExtractionReviewStatus reviewStatus;
    private final Double recordedConfidence;
    private final String recordedModelVersion;

    public EligibilityDecision(boolean eligible, ExtractionReviewStatus reviewStatus,
                               Double recordedConfidence, String recordedModelVersion) {
        this.eligible = eligible;
        this.reviewStatus = reviewStatus;
        this.recordedConfidence = recordedConfidence;
        this.recordedModelVersion = recordedModelVersion;
    }

    public boolean eligible() {
        return eligible;
    }

    public ExtractionReviewStatus reviewStatus() {
        return reviewStatus;
    }

    public Double recordedConfidence() {
        return recordedConfidence;
    }

    public String recordedModelVersion() {
        return recordedModelVersion;
    }
}
