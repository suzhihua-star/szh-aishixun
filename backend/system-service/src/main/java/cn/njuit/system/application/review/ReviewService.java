package cn.njuit.system.application.review;

import cn.njuit.system.application.audit.AuditService;
import cn.njuit.system.domain.review.ReviewDecision;
import cn.njuit.system.domain.review.ReviewRequestPolicy;
import cn.njuit.common.web.ErrorCode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 复核单（INV-10 / AC-25 / T072）：覆盖导入与权限变更的二次确认。
 *
 * <p>状态机在 {@link ReviewRequestPolicy}；只有 PENDING 可裁决，发起人不得自审。
 * 覆盖导入通过后回调 data-service 生效，回调失败则整体回滚，保持 PENDING。</p>
 */
@Service
public class ReviewService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final ReviewRequestPolicy policy = new ReviewRequestPolicy();
    private final ReviewApplier applier;

    public ReviewService(JdbcTemplate jdbc, AuditService audit, ReviewApplier applier) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.applier = applier;
    }

    /** 新建复核单：由 data-service 或前端发起，状态 PENDING。 */
    @Transactional
    public Map<String, Object> create(String reviewType, String objectType, long objectId,
            String reason, long requestedBy) {
        if (reviewType == null || reviewType.trim().isEmpty()) {
            throw new IllegalArgumentException("reviewType 不能为空");
        }
        if (objectType == null || objectType.trim().isEmpty()) {
            throw new IllegalArgumentException("objectType 不能为空");
        }
        if (requestedBy <= 0) {
            throw new IllegalArgumentException("requestedBy 不能为空");
        }
        String reviewNo = "RV-" + System.currentTimeMillis();
        jdbc.update("INSERT INTO review_request (review_no, review_type, object_type, object_id,"
                        + " requested_by, status, reason, created_at) VALUES (?, ?, ?, ?, ?, 'PENDING', ?, NOW(3))",
                reviewNo, reviewType.trim(), objectType.trim(), Long.valueOf(objectId),
                Long.valueOf(requestedBy), reason);
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT id, review_no, status FROM review_request WHERE review_no = ?",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("id", rs.getLong("id"));
                    row.put("reviewNo", rs.getString("review_no"));
                    row.put("status", rs.getString("status"));
                    return row;
                }, reviewNo);
        return rows.get(0);
    }

    /** 列表：默认只看 PENDING，最多 200 条。 */
    public List<Map<String, Object>> list(String status, int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        StringBuilder sql = new StringBuilder(
                "SELECT id, status, review_type, reason, reviewed_by FROM review_request WHERE 1 = 1");
        List<Object> args = new ArrayList<Object>();
        if (status != null && !status.trim().isEmpty()) {
            sql.append(" AND status = ?");
            args.add(status.trim());
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ?");
        args.add(Integer.valueOf(size));
        return jdbc.query(sql.toString(), (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("id", rs.getLong("id"));
            row.put("status", rs.getString("status"));
            row.put("reviewType", rs.getString("review_type"));
            row.put("reason", rs.getString("reason"));
            long reviewedBy = rs.getLong("reviewed_by");
            row.put("reviewedBy", rs.wasNull() ? null : Long.valueOf(reviewedBy));
            return row;
        }, args.toArray());
    }

    /** 裁决：APPROVED / REJECTED，只允许一次；覆盖导入通过后触发生效。 */
    @Transactional
    public Map<String, Object> decide(long id, boolean approve, String reason, long operatorId,
            String username) {
        if (operatorId <= 0) {
            throw new IllegalArgumentException("缺少操作人：X-User-Id 不能为空");
        }
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT requested_by, status, review_type, object_id FROM review_request WHERE id = ?",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("requestedBy", Long.valueOf(rs.getLong("requested_by")));
                    row.put("status", rs.getString("status"));
                    row.put("reviewType", rs.getString("review_type"));
                    row.put("objectId", Long.valueOf(rs.getLong("object_id")));
                    return row;
                }, id);
        if (rows.isEmpty()) {
            throw new NoSuchElementException("复核单不存在：" + id);
        }
        Map<String, Object> current = rows.get(0);
        long requestedBy = ((Number) current.get("requestedBy")).longValue();
        String reviewType = String.valueOf(current.get("reviewType"));
        long objectId = ((Number) current.get("objectId")).longValue();

        ReviewDecision decision = policy.decide(
                ReviewRequestPolicy.Status.valueOf(String.valueOf(current.get("status"))),
                requestedBy, operatorId, approve);
        if (decision.errorCode() == ErrorCode.REVIEW_SELF_DENIED) {
            throw new ReviewSelfDeniedException("发起人不得复核自己的单据（INV-10）");
        }
        if (decision.errorCode() == ErrorCode.STATE_CONFLICT) {
            throw new IllegalStateException("复核单已处理，当前状态：" + current.get("status"));
        }
        String target = decision.targetStatus().name();
        int updated = jdbc.update("UPDATE review_request SET status = ?, reviewed_by = ?,"
                + " reason = ?, reviewed_at = NOW(3) WHERE id = ? AND status = 'PENDING'",
                target, Long.valueOf(operatorId), reason, Long.valueOf(id));
        if (updated == 0) {
            throw new IllegalStateException("复核单已被其他操作人处理");
        }
        // 覆盖导入：审批通过才落库；失败会抛出并回滚上面的状态更新，保持 PENDING 可重试。
        if (approve && "OVERWRITE_IMPORT".equals(reviewType)) {
            applier.apply(objectId, operatorId, id);
        }
        audit.record("OTHER", "SUCCESS", operatorId, username, "REVIEW", String.valueOf(id),
                "{\"decision\":\"" + target + "\",\"reason\":\"" + escape(reason) + "\"}");
        return get(id);
    }

    private Map<String, Object> get(long id) {
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT id, status, review_type, reason, reviewed_by FROM review_request WHERE id = ?",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("id", Long.valueOf(rs.getLong("id")));
                    row.put("status", rs.getString("status"));
                    row.put("reviewType", rs.getString("review_type"));
                    row.put("reason", rs.getString("reason"));
                    long reviewedBy = rs.getLong("reviewed_by");
                    row.put("reviewedBy", rs.wasNull() ? null : Long.valueOf(reviewedBy));
                    return row;
                }, Long.valueOf(id));
        if (rows.isEmpty()) {
            throw new NoSuchElementException("复核单不存在：" + id);
        }
        return rows.get(0);
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
