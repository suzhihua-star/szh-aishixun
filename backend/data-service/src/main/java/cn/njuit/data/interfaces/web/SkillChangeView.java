package cn.njuit.data.interfaces.web;

import cn.njuit.data.application.masterdata.SkillChangeResult;

/**
 * 技能维护接口的统一返回体。
 *
 * <p>实现来源：T027。
 */
public class SkillChangeView {

    private final long skillId;
    private final int versionNo;
    private final boolean recalcRequired;
    private final boolean curriculumSyncRequired;

    public SkillChangeView(SkillChangeResult result) {
        this.skillId = result.skillId();
        this.versionNo = result.versionNo();
        this.recalcRequired = result.recalcRequired();
        this.curriculumSyncRequired = result.curriculumSyncRequired();
    }

    public long getSkillId() {
        return skillId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public boolean isRecalcRequired() {
        return recalcRequired;
    }

    public boolean isCurriculumSyncRequired() {
        return curriculumSyncRequired;
    }
}
