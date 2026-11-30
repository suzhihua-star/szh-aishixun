package cn.njuit.data.interfaces.web.dto;

import cn.njuit.data.persistence.SourceRecord;

import java.time.LocalDate;

/**
 * 数据来源视图。
 *
 * <p>实现来源：T023。
 */
public final class SourceView {

    private final long id;
    private final String code;
    private final String name;
    private final String type;
    private final boolean authorized;
    private final LocalDate authorizationDate;
    private final String status;
    private final String complianceNote;

    public SourceView(SourceRecord record) {
        this.id = record.getId() == null ? 0L : record.getId().longValue();
        this.code = record.getSourceCode();
        this.name = record.getSourceName();
        this.type = record.getSourceType();
        this.authorized = record.isAuthorized();
        this.authorizationDate = record.getAuthorizationDate();
        this.status = record.getStatus();
        this.complianceNote = record.getComplianceNote();
    }

    public long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public boolean isAuthorized() {
        return authorized;
    }

    public LocalDate getAuthorizationDate() {
        return authorizationDate;
    }

    public String getStatus() {
        return status;
    }

    public String getComplianceNote() {
        return complianceNote;
    }
}
