package cn.njuit.ai.domain.forecast;

/**
 * 预警类型。
 *
 * <p>实现来源：T020 / REQ-08。
 */
public enum AlertType {
    /** 技能需求激增。 */
    SKILL_SURGE,
    /** 技能需求下降。 */
    SKILL_DECLINE,
    /** 岗位需求上升。 */
    JOB_DEMAND_RISE,
    /** 岗位需求下降。 */
    JOB_DEMAND_FALL,
    /** 数据缺口。 */
    DATA_GAP,
    /** 模型漂移。 */
    MODEL_DRIFT
}
