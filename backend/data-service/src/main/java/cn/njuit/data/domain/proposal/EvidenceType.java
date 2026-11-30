package cn.njuit.data.domain.proposal;

/**
 * 建议依据的类型：每条依据都指向可回溯的数据对象（INV-05）。
 *
 * <p>实现来源：T018。
 */
public enum EvidenceType {
    /** 统计数据结果。 */
    STAT_RESULT,
    /** 预测结果。 */
    FORECAST_RESULT,
    /** 数据质量问题。 */
    QUALITY_ISSUE,
    /** 记录版本。 */
    RECORD_VERSION
}
