package cn.njuit.system.application.audit;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 审计写入与查询（AC-20 / AC-22）。
 *
 * <p>实现来源：T042（AC-21 拒绝留痕）与 T044。写入使用 REQUIRES_NEW 独立事务：
 * 主操作回滚不影响审计，审计不可用时由调用方转 503。
 */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 写一条审计。eventType 必须匹配 DDL 枚举。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String eventType, String result, Long userId, String username,
            String objectType, String objectId, String detailJson) {
        jdbc.update("INSERT INTO audit_log (user_id, username, event_type, object_type, object_id,"
                        + " result, detail, log_date) VALUES (?, ?, ?, ?, ?, ?, CAST(? AS JSON), CURRENT_DATE)",
                userId, username, eventType, objectType, objectId, result, detailJson);
    }

    /** 拒绝留痕：event_type 取 OTHER（DDL 枚举无 PERMISSION_DENIED），result=DENIED。 */
    public void recordDenied(long userId, String username, String permissionCode,
            String objectType, String objectId) {
        record("OTHER", "DENIED", userId, username, "PERMISSION",
                objectType + ":" + objectId,
                "{\"permission\":\"" + permissionCode + "\",\"objectType\":\"" + objectType
                        + "\",\"objectId\":\"" + objectId + "\"}");
    }

    /** 最近审计行（调试/测试辅助）。 */
    public List<Map<String, Object>> latest(int limit) {
        return jdbc.queryForList("SELECT id, user_id, event_type, object_type, object_id, result"
                + " FROM audit_log ORDER BY id DESC LIMIT ?", limit);
    }
}
