package cn.njuit.data.application.trace;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 单条招聘记录的溯源视图（AC-05）。
 *
 * <p>实现来源：T025。
 */
public final class PostingTrace {

    private final long postingId;
    private final long sourceId;
    private final String sourceCode;
    private final String sourceName;
    private final Long batchId;
    private final String batchNo;
    private final LocalDateTime importedAt;
    private final Long importedBy;
    private final Integer salaryMin;
    private final Integer salaryMax;
    private final LocalDate publishDate;
    private final String dedupeKey;
    private final List<PostingVersion> versions;

    public PostingTrace(long postingId, long sourceId, String sourceCode, String sourceName,
                        Long batchId, String batchNo, LocalDateTime importedAt, Long importedBy,
                        Integer salaryMin, Integer salaryMax, LocalDate publishDate, String dedupeKey,
                        List<PostingVersion> versions) {
        this.postingId = postingId;
        this.sourceId = sourceId;
        this.sourceCode = sourceCode;
        this.sourceName = sourceName;
        this.batchId = batchId;
        this.batchNo = batchNo;
        this.importedAt = importedAt;
        this.importedBy = importedBy;
        this.salaryMin = salaryMin;
        this.salaryMax = salaryMax;
        this.publishDate = publishDate;
        this.dedupeKey = dedupeKey;
        this.versions = versions;
    }

    public long postingId() {
        return postingId;
    }

    public long sourceId() {
        return sourceId;
    }

    public String sourceCode() {
        return sourceCode;
    }

    public String sourceName() {
        return sourceName;
    }

    public Long batchId() {
        return batchId;
    }

    public String batchNo() {
        return batchNo;
    }

    public LocalDateTime importedAt() {
        return importedAt;
    }

    public Long importedBy() {
        return importedBy;
    }

    public Integer salaryMin() {
        return salaryMin;
    }

    public Integer salaryMax() {
        return salaryMax;
    }

    public LocalDate publishDate() {
        return publishDate;
    }

    public String dedupeKey() {
        return dedupeKey;
    }

    public List<PostingVersion> versions() {
        return versions;
    }
}
