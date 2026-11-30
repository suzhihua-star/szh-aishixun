package cn.njuit.data.domain.ingest;

import cn.njuit.common.web.ErrorCode;

/**
 * 来源准入结论。
 *
 * <p>实现来源：T010。
 */
public final class AuthorizationDecision {

    private final boolean allowed;
    private final AuthorizationDenial denial;
    private final ErrorCode errorCode;

    private AuthorizationDecision(boolean allowed, AuthorizationDenial denial, ErrorCode errorCode) {
        this.allowed = allowed;
        this.denial = denial;
        this.errorCode = errorCode;
    }

    public static AuthorizationDecision allow() {
        return new AuthorizationDecision(true, AuthorizationDenial.NONE, null);
    }

    public static AuthorizationDecision deny(AuthorizationDenial denial) {
        return new AuthorizationDecision(false, denial, ErrorCode.SOURCE_NOT_AUTHORIZED);
    }

    public boolean allowed() {
        return allowed;
    }

    public AuthorizationDenial denial() {
        return denial;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
