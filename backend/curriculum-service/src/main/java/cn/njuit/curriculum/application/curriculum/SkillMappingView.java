package cn.njuit.curriculum.application.curriculum;

import java.math.BigDecimal;

/**
 * 技能—知识点映射视图（AC-29）。
 */
public class SkillMappingView {

    private final Long skillId;
    private final Long kpId;
    private final BigDecimal weight;

    public SkillMappingView(Long skillId, Long kpId, BigDecimal weight) {
        this.skillId = skillId;
        this.kpId = kpId;
        this.weight = weight;
    }

    public Long getSkillId() {
        return skillId;
    }

    public Long getKpId() {
        return kpId;
    }

    public BigDecimal getWeight() {
        return weight;
    }
}
