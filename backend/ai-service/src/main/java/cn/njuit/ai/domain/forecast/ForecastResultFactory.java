package cn.njuit.ai.domain.forecast;

/**
 * 预测结果工厂：保证区间包含点值、方法说明不为空。
 *
 * <p>实现来源：T017。
 */
public final class ForecastResultFactory {

    public ForecastResult create(ForecastEntityType entityType, long entityId, String regionCode,
                                 int forecastYear, double value, double lower, double upper,
                                 String methodNote, String modelVersion) {
        if (entityType == null) {
            throw new IllegalArgumentException("预测对象类型不能为空");
        }
        if (methodNote == null || methodNote.trim().isEmpty()) {
            throw new IllegalArgumentException("预测必须说明方法与局限");
        }
        if (lower > upper) {
            throw new IllegalArgumentException("区间下界不能大于上界：" + lower + " > " + upper);
        }
        if (value < lower || value > upper) {
            throw new IllegalArgumentException("点估计必须落在区间内：" + value + " ∉ [" + lower + ", " + upper + "]");
        }
        return new ForecastResult(false, value, lower, upper, methodNote.trim(), modelVersion);
    }

    public ForecastResult insufficient(ForecastEntityType entityType, long entityId, String regionCode,
                                       int forecastYear, String methodNote) {
        String note = methodNote == null ? "样本不足，仅给出趋势参考" : methodNote;
        if (!note.contains("趋势参考")) {
            note = note + "（仅给出趋势参考）";
        }
        return new ForecastResult(true, null, null, null, note, null);
    }
}
