package cn.njuit.system.application.audit;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 审计写入与查询（AC-20 / AC-22）。
 *
 * <p>实现来源：T042（AC-21 拒绝留痕）与 T044。写入使用 REQUIRES_NEW 独立事务：
 * 主操作回滚不影响审计；审计不可用时抛 {@link AuditUnavailableException}，调用方转 503。
 */
@Service
public class AuditService {

    private static final Logger LOG = LoggerFactory.getLogger(AuditService.class);

    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 写一条审计。eventType 必须匹配 DDL 枚举。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String eventType, String result, Long userId, String username,
            String objectType, String objectId, String detailJson) {
        try {
            String requestId = cn.njuit.common.web.TraceId.current();
            jdbc.update("INSERT INTO audit_log (user_id, username, event_type, object_type, object_id,"
                            + " result, detail, log_date, request_id)"
                            + " VALUES (?, ?, ?, ?, ?, ?, CAST(? AS JSON), CURRENT_DATE, ?)",
                    userId, username, eventType, objectType, objectId, result, detailJson, requestId);
        } catch (DataAccessException ex) {
            // 审计写不进去时，宁可拒绝主操作（503），也不能出现无账可查的成功
            LOG.warn("审计写入失败，主操作将回滚（traceId={}, event={}, object={}:{}）",
                    cn.njuit.common.web.TraceId.current(), eventType, objectType, objectId);
            throw new AuditUnavailableException("审计写入失败", ex);
        }
    }

    /** 拒绝留痕：event_type 取 OTHER（DDL 枚举无 PERMISSION_DENIED），result=DENIED。 */
    public void recordDenied(long userId, String username, String permissionCode,
            String objectType, String objectId) {
        record("OTHER", "DENIED", userId, username, "PERMISSION",
                objectType + ":" + objectId,
                "{\"permission\":\"" + permissionCode + "\",\"objectType\":\"" + objectType
                        + "\",\"objectId\":\"" + objectId + "\"}");
    }

    /** 按条件查审计（AC-22 报表与页面用）。 */
    public List<Map<String, Object>> query(Long userId, String eventType, String result,
            LocalDate from, LocalDate to, int limit, int offset) {
        StringBuilder sql = new StringBuilder("SELECT id, event_time, username, event_type, object_type,"
                + " object_id, result FROM audit_log WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (userId != null) {
            sql.append(" AND user_id = ?");
            args.add(userId);
        }
        if (eventType != null && !eventType.isEmpty()) {
            sql.append(" AND event_type = ?");
            args.add(eventType);
        }
        if (result != null && !result.isEmpty()) {
            sql.append(" AND result = ?");
            args.add(result);
        }
        if (from != null) {
            sql.append(" AND event_time >= ?");
            args.add(java.sql.Timestamp.valueOf(from.atStartOfDay()));
        }
        if (to != null) {
            sql.append(" AND event_time < ?");
            args.add(java.sql.Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
        args.add(Math.max(1, Math.min(limit, 500)));
        args.add(Math.max(0, offset));
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    /** 导出 CSV（AC-22）：内容来自日志本身，导出动作同时入审计。 */
    public String exportCsv(LocalDate from, LocalDate to) {
        return exportCsv(from, to, "system");
    }

    public String exportCsv(LocalDate from, LocalDate to, String operator) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("结束日期不能早于开始日期");
        }
        List<Map<String, Object>> rows = query(null, null, null, from, to, 500, 0);
        String exportedAt = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        StringBuilder csv = new StringBuilder();
        csv.append("时间,用户,事件,对象,结果\n");
        for (Map<String, Object> row : rows) {
            csv.append(csvCell(row.get("event_time")))
                    .append(',').append(csvCell(row.get("username")))
                    .append(',').append(csvCell(row.get("event_type")))
                    .append(',').append(csvCell(row.get("object_type")))
                    .append(':').append(csvCell(row.get("object_id")))
                    .append(',').append(csvCell(row.get("result")))
                    .append('\n');
        }
        csv.append("# 导出时间,").append(exportedAt)
                .append(",操作人,").append(csvCell(operator))
                .append(",范围,").append(from).append(" ~ ").append(to).append('\n');
        record("DATA_EXPORT", "SUCCESS", null, operator, "EXPORT", "AUDIT_LOG",
                "{\"from\":\"" + (from == null ? "" : from) + "\",\"to\":\""
                        + (to == null ? "" : to) + "\",\"rows\":" + rows.size() + "}");
        return csv.toString();
    }

    private static String csvCell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (text.indexOf(',') >= 0 || text.indexOf('"') >= 0 || text.indexOf('\n') >= 0) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }

    /** 最近审计行（调试/测试辅助）。 */
    public List<Map<String, Object>> latest(int limit) {
        return jdbc.queryForList("SELECT id, user_id, event_type, object_type, object_id, result"
                + " FROM audit_log ORDER BY id DESC LIMIT ?", limit);
    }
}
