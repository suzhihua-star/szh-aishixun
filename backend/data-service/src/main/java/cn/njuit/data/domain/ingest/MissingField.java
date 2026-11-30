package cn.njuit.data.domain.ingest;

/**
 * 待补全字段的类型：缺失的记录进入隔离区，不参与统计与预测（INV-09）。
 *
 * <p>实现来源：T012。
 */
public enum MissingField {
    /** 岗位技能要求缺失。 */
    SKILL_REQUIREMENT,
    /** 职位描述过短，不足以抽取技能。 */
    DESCRIPTION_TOO_SHORT
}
