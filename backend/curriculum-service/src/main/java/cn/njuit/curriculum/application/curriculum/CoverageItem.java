package cn.njuit.curriculum.application.curriculum;

import java.util.ArrayList;
import java.util.List;

/**
 * 课程覆盖的知识点及其关联技能。
 *
 * <p>实现来源：T036。
 */
public class CoverageItem {

    private final Long kpId;
    private final String kpCode;
    private final String kpName;
    private final String coverageLevel;
    private final List<Long> skillIds;

    public CoverageItem(Long kpId, String kpCode, String kpName, String coverageLevel, List<Long> skillIds) {
        this.kpId = kpId;
        this.kpCode = kpCode;
        this.kpName = kpName;
        this.coverageLevel = coverageLevel;
        this.skillIds = skillIds == null ? new ArrayList<>() : new ArrayList<>(skillIds);
    }

    public Long getKpId() {
        return kpId;
    }

    public String getKpCode() {
        return kpCode;
    }

    public String getKpName() {
        return kpName;
    }

    public String getCoverageLevel() {
        return coverageLevel;
    }

    public List<Long> getSkillIds() {
        return new ArrayList<>(skillIds);
    }
}
