package cn.njuit.curriculum.persistence;

/**
 * 知识点—技能映射的一行（只读，用于把 skill_kp 聚合进知识点视图）。
 */
public class SkillKpLinkRow {

    private Long kpId;
    private Long skillId;

    public Long getKpId() {
        return kpId;
    }

    public void setKpId(Long kpId) {
        this.kpId = kpId;
    }

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }
}
