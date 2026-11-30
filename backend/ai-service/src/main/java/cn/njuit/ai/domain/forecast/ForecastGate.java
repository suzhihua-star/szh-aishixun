package cn.njuit.ai.domain.forecast;

import cn.njuit.common.domain.ForecastHorizon;
import cn.njuit.common.web.ErrorCode;

/**
 * 预测门禁：样本量与预测年限决定能否输出点估计（INV-03、RSK-04）。
 *
 * <p>实现来源：T017。
 */
public final class ForecastGate {

    private final int minSampleSize;

    public ForecastGate(int minSampleSize) {
        if (minSampleSize <= 0) {
            throw new IllegalArgumentException("最小样本量必须为正数，实际 " + minSampleSize);
        }
        this.minSampleSize = minSampleSize;
    }

    public GateResult evaluate(int sampleSize, ForecastHorizon horizon, String methodNote) {
        boolean enoughSample = sampleSize >= minSampleSize;
        boolean hasMethod = methodNote != null && !methodNote.trim().isEmpty();
        if (!enoughSample) {
            return new GateResult(false, ErrorCode.INSUFFICIENT_SAMPLE, false);
        }
        if (horizon == null || !hasMethod) {
            return new GateResult(false, ErrorCode.INVALID_ARGUMENT, false);
        }
        return new GateResult(true, null, true);
    }

    public int minSampleSize() {
        return minSampleSize;
    }
}
