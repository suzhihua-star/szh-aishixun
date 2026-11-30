package cn.njuit.common.web;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * 链路追踪上下文。
 *
 * <p>TraceId 由网关生成并通过 {@code X-Trace-Id} 透传；服务内若无上游值则本地生成。
 * 实现来源：T002 / plan.md#1 D7。
 */
public final class TraceId {

    public static final String HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    private TraceId() {
    }

    /** 取当前线程 MDC 中的 TraceId；无上下文时返回空串，便于序列化断言。 */
    public static String current() {
        String value = MDC.get(MDC_KEY);
        return value == null ? "" : value;
    }

    /** 生成 32 位无连字符 TraceId。 */
    public static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** 规整上游值：空白或非法字符视为无效，重新生成。 */
    public static String normalize(String candidate) {
        if (candidate == null) {
            return newId();
        }
        String trimmed = candidate.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return newId();
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return newId();
            }
        }
        return trimmed;
    }
}
