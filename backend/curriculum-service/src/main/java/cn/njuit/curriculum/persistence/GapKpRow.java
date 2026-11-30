package cn.njuit.curriculum.persistence;

/**
 * 缺口知识点行（被技能需要但课程未覆盖）。
 *
 * <p>实现来源：T036。
 */
public class GapKpRow {

    private Long kpId;
    private String kpCode;
    private String kpName;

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
}
