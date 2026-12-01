package cn.njuit.system.application.audit;

import cn.njuit.common.web.ErrorCode;

/**
 * 审计不可用（AC-20 / AC-22）。
 *
 * <p>实现来源：T044。审计写入失败时，调用方必须拒绝继续主操作并转 503，
 * 不允许「账没记上但事已办成」。
 */
public class AuditUnavailableException extends RuntimeException {

    private final ErrorCode errorCode;

    public AuditUnavailableException(String message, Throwable cause) {
        super(message, cause);
        this.errorCode = ErrorCode.AUDIT_UNAVAILABLE;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
