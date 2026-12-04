package cn.njuit.data.application.ingest;

import cn.njuit.data.application.trace.PostingTraceService;
import cn.njuit.data.persistence.ImportBatchMapper;
import cn.njuit.data.persistence.OverwriteStagingMapper;
import cn.njuit.data.persistence.OverwriteStagingRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 覆盖导入复核（INV-10 / AC-25 / T072）。
 *
 * <p>复核通过前只写暂存表，原数据保持不变；通过后逐行生效并写版本快照，
 * 驳回则整批终止。复核人不得是发起人，由 system-service 的复核单保证。</p>
 */
@Service
public class OverwriteReviewService {

    private final OverwriteStagingMapper stagingMapper;
    private final ImportBatchMapper importBatchMapper;
    private final PostingTraceService postingTraceService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public OverwriteReviewService(OverwriteStagingMapper stagingMapper,
                                  ImportBatchMapper importBatchMapper,
                                  PostingTraceService postingTraceService,
                                  JdbcTemplate jdbcTemplate,
                                  ObjectMapper objectMapper) {
        this.stagingMapper = stagingMapper;
        this.importBatchMapper = importBatchMapper;
        this.postingTraceService = postingTraceService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void capture(long batchId, List<OverwriteCandidate> candidates) {
        for (OverwriteCandidate candidate : candidates) {
            OverwriteStagingRecord record = new OverwriteStagingRecord();
            record.setBatchId(batchId);
            record.setPostingId(candidate.postingId());
            record.setRowNo(candidate.row().rowNo());
            record.setPayloadJson(toJson(candidate));
            record.setStatus("PENDING");
            stagingMapper.insert(record);
        }
    }

    @Transactional
    public OverwriteApplyOutcome apply(long batchId, boolean approved, long reviewerId) {
        List<OverwriteStagingRecord> pending = stagingMapper.findPendingByBatch(batchId);
        if (pending.isEmpty()) {
            throw new IllegalStateException("NO_PENDING_OVERWRITE：批次没有待复核的覆盖写入");
        }
        if (!approved) {
            stagingMapper.markRejectedByBatch(batchId);
            importBatchMapper.updateResult(batchId, "REJECTED", 0, 0,
                    "复核驳回，原数据保持不变（INV-10）");
            return new OverwriteApplyOutcome(batchId, false, 0, "REJECTED");
        }
        for (OverwriteStagingRecord record : pending) {
            Map<String, Object> payload = readPayload(record.getPayloadJson());
            long postingId = record.getPostingId();
            Map<String, Object> old = postingTraceService.currentSnapshot(postingId);
            List<String> changed = new ArrayList<String>();
            collect(changed, old, "salary_min", payload.get("salary_min"));
            collect(changed, old, "salary_max", payload.get("salary_max"));
            changed.add("batch_id");
            changed.add("imported_at");
            changed.add("imported_by");
            changed.add("import_row_no");
            postingTraceService.recordOverwrite(postingId, batchId, reviewerId, old, changed);
            jdbcTemplate.update("UPDATE job_posting SET salary_min = ?, salary_max = ?, batch_id = ?,"
                            + " imported_at = NOW(), imported_by = ?, import_row_no = ?, status = 'ACTIVE'"
                            + " WHERE id = ?",
                    toInteger(payload.get("salary_min")), toInteger(payload.get("salary_max")),
                    Long.valueOf(batchId), Long.valueOf(reviewerId),
                    Integer.valueOf(record.getRowNo()), Long.valueOf(postingId));
            stagingMapper.markApplied(record.getId().longValue());
        }
        importBatchMapper.updateResult(batchId, "IMPORTED", pending.size(), 0,
                "复核通过：覆盖已生效（INV-10）");
        return new OverwriteApplyOutcome(batchId, true, pending.size(), "IMPORTED");
    }

    private String toJson(OverwriteCandidate candidate) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("posting_id", Long.valueOf(candidate.postingId()));
        payload.put("row_no", Integer.valueOf(candidate.row().rowNo()));
        payload.put("salary_min", candidate.row().salaryMin());
        payload.put("salary_max", candidate.row().salaryMax());
        LocalDate publishDate = candidate.row().publishDate();
        payload.put("publish_date", publishDate == null ? null : publishDate.toString());
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("覆盖暂存序列化失败", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readPayload(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            throw new IllegalStateException("覆盖暂存反序列化失败", e);
        }
    }

    private void collect(List<String> changed, Map<String, Object> old, String field, Object newValue) {
        Object previous = old.get(field);
        if (newValue == null || previous == null || !previous.equals(newValue)) {
            changed.add(field);
        }
    }

    private Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        return Integer.valueOf(((Number) value).intValue());
    }

    /** 供控制层返回 JSON；Jackson 需要 getter。 */
    public static final class OverwriteApplyOutcome {
        private final long batchId;
        private final boolean approved;
        private final int appliedRows;
        private final String status;

        OverwriteApplyOutcome(long batchId, boolean approved, int appliedRows, String status) {
            this.batchId = batchId;
            this.approved = approved;
            this.appliedRows = appliedRows;
            this.status = status;
        }

        public long getBatchId() {
            return batchId;
        }

        public boolean isApproved() {
            return approved;
        }

        public int getAppliedRows() {
            return appliedRows;
        }

        public String getStatus() {
            return status;
        }
    }
}
