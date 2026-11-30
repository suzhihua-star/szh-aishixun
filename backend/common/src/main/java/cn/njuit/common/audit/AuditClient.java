package cn.njuit.common.audit;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 审计写入端口：由 system-service 实现，各服务只依赖接口。
 *
 * <p>实现来源：T002 / spec.md INV-02（审计只读且不可绕过）。
 */
public interface AuditClient {

    /**
     * 记录一条审计事件。
     *
     * <p>审计不可用时由实现方抛出错误，调用方据此回滚主操作（INV-02）。
     */
    void record(AuditEvent event);

    /** 审计事件值对象。 */
    final class AuditEvent {

        private final String operatorId;
        private final String action;
        private final String targetType;
        private final String targetId;
        private final String detail;
        private final String traceId;
        private final LocalDateTime occurredAt;

        private AuditEvent(String operatorId, String action, String targetType, String targetId,
                           String detail, String traceId, LocalDateTime occurredAt) {
            this.operatorId = operatorId;
            this.action = action;
            this.targetType = targetType;
            this.targetId = targetId;
            this.detail = detail;
            this.traceId = traceId;
            this.occurredAt = occurredAt;
        }

        public static AuditEvent of(String operatorId, String action, String targetType, String targetId,
                                    String detail, String traceId) {
            Objects.requireNonNull(operatorId, "operatorId");
            Objects.requireNonNull(action, "action");
            return new AuditEvent(operatorId, action, targetType, targetId, detail, traceId,
                    LocalDateTime.now());
        }

        public String getOperatorId() {
            return operatorId;
        }

        public String getAction() {
            return action;
        }

        public String getTargetType() {
            return targetType;
        }

        public String getTargetId() {
            return targetId;
        }

        public String getDetail() {
            return detail;
        }

        public String getTraceId() {
            return traceId;
        }

        public LocalDateTime getOccurredAt() {
            return occurredAt;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            map.put("operatorId", operatorId);
            map.put("action", action);
            map.put("targetType", targetType);
            map.put("targetId", targetId);
            map.put("detail", detail);
            map.put("traceId", traceId);
            map.put("occurredAt", occurredAt);
            return map;
        }
    }
}
