package cn.njuit.data.domain.ingest;

import java.time.LocalDate;

/**
 * 数据来源：只有完成授权登记的来源才能入库（spec.md INV-07）。
 *
 * <p>实现来源：T011。
 */
public final class DataSource {

    private final String code;
    private final String name;
    private final SourceType type;
    private final boolean authorized;
    private final LocalDate authorizationDate;
    private final SourceStatus status;
    private final String complianceNote;

    public DataSource(String code, String name, SourceType type, boolean authorized,
                      LocalDate authorizationDate, SourceStatus status, String complianceNote) {
        this.code = code;
        this.name = name;
        this.type = type;
        this.authorized = authorized;
        this.authorizationDate = authorizationDate;
        this.status = status;
        this.complianceNote = complianceNote;
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public SourceType type() {
        return type;
    }

    public boolean authorized() {
        return authorized;
    }

    public LocalDate authorizationDate() {
        return authorizationDate;
    }

    public SourceStatus status() {
        return status;
    }

    public String complianceNote() {
        return complianceNote;
    }
}
