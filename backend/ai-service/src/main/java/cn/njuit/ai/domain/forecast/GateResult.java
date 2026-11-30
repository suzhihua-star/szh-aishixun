package cn.njuit.ai.domain.forecast;

import cn.njuit.common.web.ErrorCode;

/**
 * 预测门禁结论：样本不足时只允许给出趋势参考，不输出点估计（spec AC-13）。
 *
 * <p>实现来源：T020。
 */
public final class GateResult {

    private final boolean allowed;
    private final ErrorCode errorCode;
    private final boolean hasPointEstimate;

    public GateResult(boolean allowed, ErrorCode errorCode, boolean hasPointEstimate) {
        this.allowed = allowed;
        this.errorCode = errorCode;
        this.hasPointEstimate = hasPointEstimate;
    }

    public boolean allowed() {
        return allowed;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public boolean hasPointEstimate() {
        return hasPointEstimate;
    }
}
