package cn.njuit.curriculum.application.curriculum;

import java.math.BigDecimal;

/**
 * 技能—知识点映射的输入（AC-29）。
 *
 * <p>weight 为可选的映射强度，写入 skill_kp.confidence；不传表示人工映射、无置信度。
 */
public class SkillMappingCommand {

    private Long skillId;
    private Long kpId;
    private BigDecimal weight;

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }

    public Long getKpId() {
        return kpId;
    }

    public void setKpId(Long kpId) {
        this.kpId = kpId;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public void setWeight(BigDecimal weight) {
        this.weight = weight;
    }
}
