package cn.njuit.data.application.trace;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 一次覆盖留存的历史版本（AC-06）。
 *
 * <p>实现来源：T025。
 */
public final class PostingVersion {

    private final Integer versionNo;
    private final String changeType;
    private final List<String> changedFields;
    private final Long operatorId;
    private final LocalDateTime createdAt;
    private final String snapshot;

    public PostingVersion(Integer versionNo, String changeType, List<String> changedFields,
                          Long operatorId, LocalDateTime createdAt, String snapshot) {
        this.versionNo = versionNo;
        this.changeType = changeType;
        this.changedFields = changedFields;
        this.operatorId = operatorId;
        this.createdAt = createdAt;
        this.snapshot = snapshot;
    }

    public Integer versionNo() {
        return versionNo;
    }

    public String changeType() {
        return changeType;
    }

    public List<String> changedFields() {
        return changedFields;
    }

    public Long operatorId() {
        return operatorId;
    }

    public LocalDateTime createdAt() {
        return createdAt;
    }

    public String snapshot() {
        return snapshot;
    }
}
