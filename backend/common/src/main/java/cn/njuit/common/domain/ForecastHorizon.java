package cn.njuit.common.domain;

/**
 * 预测跨度：1–2 年、年度滚动（spec.md REQ-07；AC-13）。
 *
 * <p>实现来源：T017 / T021。
 */
public final class ForecastHorizon {

    public static final int MIN_YEARS = 1;
    public static final int MAX_YEARS = 2;

    private final int years;

    private ForecastHorizon(int years) {
        this.years = years;
    }

    public static ForecastHorizon of(int years) {
        if (years < MIN_YEARS || years > MAX_YEARS) {
            throw new IllegalArgumentException("预测跨度必须在 " + MIN_YEARS + "–" + MAX_YEARS + " 年之间，实际 " + years);
        }
        return new ForecastHorizon(years);
    }

    public int years() {
        return years;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ForecastHorizon && ((ForecastHorizon) o).years == years;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(years);
    }

    @Override
    public String toString() {
        return years + " 年";
    }
}
