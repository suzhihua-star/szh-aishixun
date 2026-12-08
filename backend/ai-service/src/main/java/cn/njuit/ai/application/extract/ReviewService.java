package cn.njuit.ai.application.extract;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 抽取结果的人工复核：只有 PENDING 可操作，复核后同步 job_skill 的门控状态（AC-08）。
 *
 * <p>实现来源：T029。
 */
@Service
public class ReviewService {

    private final JdbcTemplate jdbcTemplate;
    /** job_skill 属于 data_db；测试同库时前缀为空。 */
    private final String dataPrefix;

    public ReviewService(JdbcTemplate jdbcTemplate,
            @org.springframework.beans.factory.annotation.Value("${app.db.data-schema:data_db}") String dataSchema) {
        this.jdbcTemplate = jdbcTemplate;
        String schema = dataSchema == null ? "" : dataSchema.trim();
        this.dataPrefix = schema.isEmpty() ? "" : schema + ".";
    }

    /** 复核通过：结果与 job_skill 同时置 APPROVED，stat_eligible 随生成列翻转。 */
    @Transactional
    public void approve(long resultId, long reviewerId) {
        Map<String, Object> row = requirePending(resultId);
        jdbcTemplate.update("UPDATE extract_result SET review_status = 'APPROVED', reviewed_by = ?,"
                + " reviewed_at = CURRENT_TIMESTAMP(3) WHERE id = ?", Long.valueOf(reviewerId), Long.valueOf(resultId));
        syncJobSkill(row, "APPROVED", reviewerId, null);
    }

    /** 复核驳回：保留原文与原因，不进入统计。 */
    @Transactional
    public void reject(long resultId, long reviewerId, String note) {
        Map<String, Object> row = requirePending(resultId);
        jdbcTemplate.update("UPDATE extract_result SET review_status = 'REJECTED', reviewed_by = ?,"
                        + " reviewed_at = CURRENT_TIMESTAMP(3), review_note = ? WHERE id = ?",
                Long.valueOf(reviewerId), note, Long.valueOf(resultId));
        syncJobSkill(row, "REJECTED", reviewerId, note);
    }

    private Map<String, Object> requirePending(long resultId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT job_id, skill_id, posting_id, review_status FROM extract_result WHERE id = ?",
                Long.valueOf(resultId));
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("抽取结果不存在：" + resultId);
        }
        Map<String, Object> row = rows.get(0);
        Object status = row.get("review_status");
        if (!"PENDING".equals(String.valueOf(status))) {
            throw new IllegalArgumentException("仅待复核结果可操作，当前状态：" + status);
        }
        return row;
    }

    private void syncJobSkill(Map<String, Object> row, String reviewStatus, long reviewerId, String note) {
        Long jobId = toLong(row.get("job_id"));
        Long skillId = toLong(row.get("skill_id"));
        Long postingId = toLong(row.get("posting_id"));
        if (jobId == null || skillId == null) {
            return;
        }
        jdbcTemplate.update("UPDATE " + dataPrefix + "job_skill SET review_status = ?, reviewed_by = ?,"
                        + " reviewed_at = CURRENT_TIMESTAMP(3) WHERE job_id = ? AND skill_id = ? AND posting_id <=> ?",
                reviewStatus, Long.valueOf(reviewerId), jobId, skillId, postingId);
    }

    private Long toLong(Object value) {
        return value == null ? null : Long.valueOf(((Number) value).longValue());
    }
}
