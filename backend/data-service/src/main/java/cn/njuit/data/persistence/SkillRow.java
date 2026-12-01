package cn.njuit.data.persistence;

/**
 * 技能列表行（TABLE-06 + 别名计数）。
 *
 * <p>实现来源：T052（前端技能复核页所需列表查询）。
 */
public class SkillRow {

    private long id;
    private String skillCode;
    private String skillName;
    private String skillType;
    private String status;
    private Long mergedIntoId;
    private int versionNo;
    private int aliasCount;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getSkillCode() {
        return skillCode;
    }

    public void setSkillCode(String skillCode) {
        this.skillCode = skillCode;
    }

    public String getSkillName() {
        return skillName;
    }

    public void setSkillName(String skillName) {
        this.skillName = skillName;
    }

    public String getSkillType() {
        return skillType;
    }

    public void setSkillType(String skillType) {
        this.skillType = skillType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getMergedIntoId() {
        return mergedIntoId;
    }

    public void setMergedIntoId(Long mergedIntoId) {
        this.mergedIntoId = mergedIntoId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(int versionNo) {
        this.versionNo = versionNo;
    }

    public int getAliasCount() {
        return aliasCount;
    }

    public void setAliasCount(int aliasCount) {
        this.aliasCount = aliasCount;
    }
}
