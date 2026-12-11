package cn.njuit.curriculum.persistence;

/**
 * 知识点行（TABLE-22 knowledge_point），供课程增设时选择初始覆盖点。
 */
public class KpRow {

    private Long id;
    private String kpCode;
    private String kpName;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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
