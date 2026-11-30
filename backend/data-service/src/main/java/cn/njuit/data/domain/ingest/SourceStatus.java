package cn.njuit.data.domain.ingest;

/**
 * 数据来源状态：只有 ACTIVE 的来源可以继续入库。
 *
 * <p>实现来源：T010。
 */
public enum SourceStatus {
    /** 正常可用。 */
    ACTIVE,
    /** 暂停（合规复核、授权到期未续期等）。 */
    SUSPENDED,
    /** 已停用。 */
    RETIRED
}
