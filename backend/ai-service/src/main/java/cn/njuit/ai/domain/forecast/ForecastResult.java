package cn.njuit.ai.domain.forecast;

/**
 * 预测结果：数值 + 区间 + 方法说明 + 模型版本，样本不足时只带趋势参考（INV-03）。
 *
 * <p>实现来源：T020。
 */
public final class ForecastResult {

    private final boolean insufficientFlag;
    private final Double value;
    private final Double lowerBound;
    private final Double upperBound;
    private final String methodNote;
    private final String modelVersion;

    ForecastResult(boolean insufficientFlag, Double value, Double lowerBound, Double upperBound,
                   String methodNote, String modelVersion) {
        this.insufficientFlag = insufficientFlag;
        this.value = value;
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
        this.methodNote = methodNote;
        this.modelVersion = modelVersion;
    }

    public boolean insufficientFlag() {
        return insufficientFlag;
    }

    public Double value() {
        return value;
    }

    public Double lowerBound() {
        return lowerBound;
    }

    public Double upperBound() {
        return upperBound;
    }

    public String methodNote() {
        return methodNote;
    }

    public String modelVersion() {
        return modelVersion;
    }
}
