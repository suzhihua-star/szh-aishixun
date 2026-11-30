package cn.njuit.curriculum.application.curriculum;

import java.util.ArrayList;
import java.util.List;

/**
 * 未覆盖缺口：被岗位技能需要、但课程尚未覆盖的知识点（AC-17 显式标注）。
 *
 * <p>实现来源：T036。
 */
public class CoverageGap {

    private final Long kpId;
    private final String kpCode;
    private final String kpName;
    private final List<Long> skillIds;

    public CoverageGap(Long kpId, String kpCode, String kpName, List<Long> skillIds) {
        this.kpId = kpId;
        this.kpCode = kpCode;
        this.kpName = kpName;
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

    public List<Long> getSkillIds() {
        return new ArrayList<>(skillIds);
    }

    /** 缺口始终显式标注，便于前端以警示样式呈现。 */
    public boolean isExplicitGap() {
        return true;
    }
}
