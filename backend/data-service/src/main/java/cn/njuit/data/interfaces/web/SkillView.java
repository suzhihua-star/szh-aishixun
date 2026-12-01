package cn.njuit.data.interfaces.web;

/**
 * 技能列表视图（复核页使用）。
 *
 * <p>实现来源：T052。
 */
public class SkillView {

    private final long id;
    private final String skillCode;
    private final String skillName;
    private final String skillType;
    private final String status;
    private final Long mergedIntoId;
    private final int versionNo;
    private final int aliasCount;

    public SkillView(long id, String skillCode, String skillName, String skillType,
                     String status, Long mergedIntoId, int versionNo, int aliasCount) {
        this.id = id;
        this.skillCode = skillCode;
        this.skillName = skillName;
        this.skillType = skillType;
        this.status = status;
        this.mergedIntoId = mergedIntoId;
        this.versionNo = versionNo;
        this.aliasCount = aliasCount;
    }

    public long getId() {
        return id;
    }

    public String getSkillCode() {
        return skillCode;
    }

    public String getSkillName() {
        return skillName;
    }

    public String getSkillType() {
        return skillType;
    }

    public String getStatus() {
        return status;
    }

    public Long getMergedIntoId() {
        return mergedIntoId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public int getAliasCount() {
        return aliasCount;
    }
}
