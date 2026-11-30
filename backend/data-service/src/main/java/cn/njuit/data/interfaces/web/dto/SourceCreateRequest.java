package cn.njuit.data.interfaces.web.dto;

/**
 * 登记数据来源的请求体。
 *
 * <p>实现来源：T023。
 */
public final class SourceCreateRequest {

    private String code;
    private String name;
    private String type;
    private String complianceNote;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getComplianceNote() {
        return complianceNote;
    }

    public void setComplianceNote(String complianceNote) {
        this.complianceNote = complianceNote;
    }
}
