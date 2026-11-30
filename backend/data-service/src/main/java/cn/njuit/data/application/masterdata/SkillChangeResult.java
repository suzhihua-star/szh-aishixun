package cn.njuit.data.application.masterdata;

/**
 * 技能维护结果（AC-10、AC-11）。
 *
 * <p>实现来源：T027。
 */
public final class SkillChangeResult {

    private final long skillId;
    private final int versionNo;
    private final boolean recalcRequired;
    private final boolean curriculumSyncRequired;

    public SkillChangeResult(long skillId, int versionNo, boolean recalcRequired,
                             boolean curriculumSyncRequired) {
        this.skillId = skillId;
        this.versionNo = versionNo;
        this.recalcRequired = recalcRequired;
        this.curriculumSyncRequired = curriculumSyncRequired;
    }

    public long skillId() {
        return skillId;
    }

    public int versionNo() {
        return versionNo;
    }

    /** AC-10：修正后受影响的统计需要重算。 */
    public boolean recalcRequired() {
        return recalcRequired;
    }

    /** AC-11：课程映射（curriculum_db.skill_kp）需要同步。 */
    public boolean curriculumSyncRequired() {
        return curriculumSyncRequired;
    }
}
