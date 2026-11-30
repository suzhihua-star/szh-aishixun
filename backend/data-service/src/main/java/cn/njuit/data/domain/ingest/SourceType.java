package cn.njuit.data.domain.ingest;

/**
 * 数据来源类型：决定准入与合规说明的措辞（spec.md INV-07）。
 *
 * <p>实现来源：T010。
 */
public enum SourceType {
    /** 政府公开统计。 */
    GOV_STAT,
    /** 招聘平台公开信息。 */
    PLATFORM_PUBLIC,
    /** 行业报告/协会资料。 */
    INDUSTRY_REPORT,
    /** 校企合作提供。 */
    SCHOOL_COOP,
    /** 采购人提供。 */
    PURCHASED,
    /** 人工补录。 */
    MANUAL
}
