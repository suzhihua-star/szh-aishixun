package cn.njuit.ai.domain.extract;

/**
 * 抽取结果的复核状态。
 *
 * <p>实现来源：T016。
 */
public enum ExtractionReviewStatus {
    /** 待人工复核。 */
    PENDING,
    /** 人工复核通过。 */
    APPROVED,
    /** 低风险字段按阈值自动生效。 */
    AUTO_APPROVED,
    /** 人工复核驳回。 */
    REJECTED
}
