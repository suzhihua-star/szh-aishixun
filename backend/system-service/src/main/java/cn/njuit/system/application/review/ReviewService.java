package cn.njuit.system.application.review;

import cn.njuit.system.application.audit.AuditService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 复核单（INV-10 / AC-25）：覆盖导入与权限变更的二次确认。
 *
 * <p>只有 PENDING 可裁决；发起人不得自审；裁决与审计写入同一事务，
 * 审计不可用时整体回滚，避免「复核过了但查不到账」。</p>
 */
@Service
public class ReviewService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public ReviewService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /** 列表：默认只看 PENDING，最多 200 条。 */
    public List<Map<String, Object>> list(String status, int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        StringBuilder sql = new StringBuilder(
                "SELECT id, status, review_type, reason, reviewed_by FROM review_request WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.trim().isEmpty()) {
            sql.append(" AND status = ?");
            args.add(status.trim());
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ?");
        args.add(size);
        return jdbc.query(sql.toString(), (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getLong("id"));
            row.put("status", rs.getString("status"));
            row.put("reviewType", rs.getString("review_type"));
            row.put("reason", rs.getString("reason"));
            long reviewedBy = rs.getLong("reviewed_by");
            row.put("reviewedBy", rs.wasNull() ? null : reviewedBy);
            return row;
        }, args.toArray());
    }

    /** 裁决：APPROVED / REJECTED，只允许一次。 */
    @Transactional
    public Map<String, Object> decide(long id, boolean approve, String reason, long operatorId,
            String username) {
        if (operatorId <= 0) {
            throw new IllegalArgumentException("缺少操作人：X-User-Id 不能为空");
        }
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT requested_by, status FROM review_request WHERE id = ?",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("requestedBy", rs.getLong("requested_by"));
                    row.put("status", rs.getString("status"));
                    return row;
                }, id);
        if (rows.isEmpty()) {
            throw new NoSuchElementException("复核单不存在：" + id);
        }
        long requestedBy = ((Number) rows.get(0).get("requestedBy")).longValue();
        String current = String.valueOf(rows.get(0).get("status"));
        if (!"PENDING".equals(current)) {
            throw new IllegalStateException("复核单已处理，当前状态：" + current);
        }
        if (requestedBy == operatorId) {
            throw new ReviewSelfDeniedException("发起人不得复核自己的单据（INV-10）");
        }
        String target = approve ? "APPROVED" : "REJECTED";
        int updated = jdbc.update("UPDATE review_request SET status = ?, reviewed_by = ?,"
                + " reason = ?, reviewed_at = NOW(3) WHERE id = ? AND status = 'PENDING'",
                target, operatorId, reason, id);
        if (updated == 0) {
            throw new IllegalStateException("复核单已被其他操作人处理");
        }
        audit.record("OTHER", "SUCCESS", operatorId, username, "REVIEW", String.valueOf(id),
                "{\"decision\":\"" + target + "\",\"reason\":\"" + escape(reason) + "\"}");
        return get(id);
    }

    private Map<String, Object> get(long id) {
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT id, status, review_type, reason, reviewed_by FROM review_request WHERE id = ?",
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("status", rs.getString("status"));
                    row.put("reviewType", rs.getString("review_type"));
                    row.put("reason", rs.getString("reason"));
                    long reviewedBy = rs.getLong("reviewed_by");
                    row.put("reviewedBy", rs.wasNull() ? null : reviewedBy);
                    return row;
                }, id);
        if (rows.isEmpty()) {
            throw new NoSuchElementException("复核单不存在：" + id);
        }
        return rows.get(0);
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
