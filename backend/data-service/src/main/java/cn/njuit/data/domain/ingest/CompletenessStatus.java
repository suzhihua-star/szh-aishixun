package cn.njuit.data.domain.ingest;

/**
 * 记录完整度状态。
 *
 * <p>实现来源：T012。
 */
public enum CompletenessStatus {
    /** 字段齐备，可进入统计。 */
    COMPLETE,
    /** 字段缺失，进入隔离区等待补全。 */
    PENDING_COMPLETION
}
