package cn.njuit.curriculum.persistence;

/**
 * 已覆盖知识点行（course_kp 联 knowledge_point）。
 *
 * <p>实现来源：T036。
 */
public class CoveredKpRow {

    private Long kpId;
    private String kpCode;
    private String kpName;
    private String coverageLevel;

    public Long getKpId() {
        return kpId;
    }

    public void setKpId(Long kpId) {
        this.kpId = kpId;
    }

    public String getKpCode() {
        return kpCode;
    }

    public void setKpCode(String kpCode) {
        this.kpCode = kpCode;
    }

    public String getKpName() {
        return kpName;
    }

    public void setKpName(String kpName) {
        this.kpName = kpName;
    }

    public String getCoverageLevel() {
        return coverageLevel;
    }

    public void setCoverageLevel(String coverageLevel) {
        this.coverageLevel = coverageLevel;
    }
}
