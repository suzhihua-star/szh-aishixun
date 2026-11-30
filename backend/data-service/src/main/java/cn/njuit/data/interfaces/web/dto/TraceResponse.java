package cn.njuit.data.interfaces.web.dto;

import cn.njuit.data.application.trace.PostingTrace;
import cn.njuit.data.application.trace.PostingVersion;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 单条记录溯源响应（AC-05、AC-06）。
 *
 * <p>实现来源：T025。
 */
public class TraceResponse {

    private final Long postingId;
    private final Long sourceId;
    private final String sourceCode;
    private final String sourceName;
    private final Long batchId;
    private final String batchNo;
    private final LocalDateTime importedAt;
    private final Long importedBy;
    private final Integer salaryMin;
    private final Integer salaryMax;
    private final LocalDate publishDate;
    private final List<VersionView> versions;

    private TraceResponse(PostingTrace trace) {
        this.postingId = Long.valueOf(trace.postingId());
        this.sourceId = Long.valueOf(trace.sourceId());
        this.sourceCode = trace.sourceCode();
        this.sourceName = trace.sourceName();
        this.batchId = trace.batchId();
        this.batchNo = trace.batchNo();
        this.importedAt = trace.importedAt();
        this.importedBy = trace.importedBy();
        this.salaryMin = trace.salaryMin();
        this.salaryMax = trace.salaryMax();
        this.publishDate = trace.publishDate();
        List<VersionView> list = new ArrayList<VersionView>();
        for (PostingVersion version : trace.versions()) {
            list.add(new VersionView(version));
        }
        this.versions = list;
    }

    public static TraceResponse of(PostingTrace trace) {
        return new TraceResponse(trace);
    }

    public Long getPostingId() {
        return postingId;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public String getSourceCode() {
        return sourceCode;
    }

    public String getSourceName() {
        return sourceName;
    }

    public Long getBatchId() {
        return batchId;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public LocalDateTime getImportedAt() {
        return importedAt;
    }

    public Long getImportedBy() {
        return importedBy;
    }

    public Integer getSalaryMin() {
        return salaryMin;
    }

    public Integer getSalaryMax() {
        return salaryMax;
    }

    public LocalDate getPublishDate() {
        return publishDate;
    }

    public List<VersionView> getVersions() {
        return versions;
    }

    /** 历史版本条目。 */
    public static class VersionView {

        private final Integer versionNo;
        private final String changeType;
        private final List<String> changedFields;
        private final Long operatorId;
        private final LocalDateTime createdAt;
        private final String snapshot;

        VersionView(PostingVersion version) {
            this.versionNo = version.versionNo();
            this.changeType = version.changeType();
            this.changedFields = version.changedFields();
            this.operatorId = version.operatorId();
            this.createdAt = version.createdAt();
            this.snapshot = version.snapshot();
        }

        public Integer getVersionNo() {
            return versionNo;
        }

        public String getChangeType() {
            return changeType;
        }

        public List<String> getChangedFields() {
            return changedFields;
        }

        public Long getOperatorId() {
            return operatorId;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }

        public String getSnapshot() {
            return snapshot;
        }
    }
}
