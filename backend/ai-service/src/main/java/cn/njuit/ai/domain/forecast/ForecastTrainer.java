package cn.njuit.ai.domain.forecast;

/**
 * 本地预测模型训练：OLS 线性趋势、Holt 阻尼趋势，以及回测自动选型。
 *
 * <p>为什么自研而不引第三方库：项目基线只用 Java 8 + Spring Boot，预测样本量在
 * 数十到数百个周期，OLS/Holt 都能在常量内存内完成训练；引入 PMML/ML 库会破坏
 * 内网离线部署与可复现要求（plan.md「轻量」）。
 *
 * <p>「训练」包括三步：候选模型拟合 → 滚动留出回测（最后若干期不参与拟合，只看
 * 预测误差）→ 按 MAPE 选型并用全量样本重拟合。这样每次预测都带可复现的误差指标，
 * 也能支撑「可持续评估优化」：后续样本增加后重跑，回测指标直接对比。
 */
public final class ForecastTrainer {

    public static final String LINEAR = "LINEAR";
    public static final String HOLT = "HOLT";
    public static final String AUTO = "AUTO";

    /** 发布点估计的最低样本；与 ForecastGate 保持一致。 */
    public static final int LOCAL_MIN_SAMPLE = 30;
    /** 批量排行允许的最低可观测周期，低于此值只列趋势、不给数值。 */
    public static final int MIN_OBSERVED = 12;

    private ForecastTrainer() {
    }

    /** 训练结果：绑定模型名、回测误差与未来逐月预测。 */
    public static final class Result {
        private final String modelCode;
        private final String modelLabel;
        private final Fit fit;
        private final double[] monthly;
        private final Metrics metrics;

        Result(String modelCode, String modelLabel, Fit fit, double[] monthly, Metrics metrics) {
            this.modelCode = modelCode;
            this.modelLabel = modelLabel;
            this.fit = fit;
            this.monthly = monthly;
            this.metrics = metrics;
        }

        public String getModelCode() {
            return modelCode;
        }

        public String getModelLabel() {
            return modelLabel;
        }

        public Fit getFit() {
            return fit;
        }

        public double[] getMonthly() {
            return monthly;
        }

        public Metrics getMetrics() {
            return metrics;
        }
    }

    /** 回测指标；样本不足以回测时 mape/mae/rmse 为 NaN。 */
    public static final class Metrics {
        private final String modelCode;
        private final int holdout;
        private final double mape;
        private final double mae;
        private final double rmse;
        /** 回测期绝对误差合计与实际值合计，用于跨对象汇总加权 WAPE。 */
        private final double absErrorSum;
        private final double actualSum;

        Metrics(String modelCode, int holdout, double mape, double mae, double rmse,
                double absErrorSum, double actualSum) {
            this.modelCode = modelCode;
            this.holdout = holdout;
            this.mape = mape;
            this.mae = mae;
            this.rmse = rmse;
            this.absErrorSum = absErrorSum;
            this.actualSum = actualSum;
        }

        public double getAbsErrorSum() {
            return absErrorSum;
        }

        public double getActualSum() {
            return actualSum;
        }

        public String getModelCode() {
            return modelCode;
        }

        public int getHoldout() {
            return holdout;
        }

        public double getMape() {
            return mape;
        }

        public double getMae() {
            return mae;
        }

        public double getRmse() {
            return rmse;
        }

        public boolean hasMetrics() {
            return !Double.isNaN(mape);
        }
    }

    /** 已拟合趋势：predict(h) 为从序列末尾起第 h 个周期（1-based）。 */
    public interface Fit {
        double predict(int h);

        double residualStd();

        String label();
    }

    /**
     * 训练入口。
     *
     * @param values       按时间升序的观测值
     * @param requested    LINEAR / HOLT / AUTO
     * @param horizonYears 预测年限，逐月输出 12*horizonYears 个点
     */
    public static Result train(double[] values, String requested, int horizonYears) {
        if (values == null || values.length < 2) {
            throw new IllegalArgumentException("训练样本至少 2 期");
        }
        if (horizonYears <= 0) {
            throw new IllegalArgumentException("预测年限必须为正数");
        }
        String mode = requested == null ? AUTO : requested.trim().toUpperCase();
        if (MIMO.equals(mode)) {
            throw new IllegalArgumentException("MIMO 由大模型客户端处理，不走本地训练");
        }
        int steps = horizonYears * 12;
        if (AUTO.equals(mode)) {
            Metrics linearMetrics = backtest(values, LINEAR);
            Metrics holtMetrics = backtest(values, HOLT);
            String chosen = choose(linearMetrics, holtMetrics);
            Fit fit = fit(values, chosen);
            return new Result(chosen, label(chosen), fit, forecast(fit, steps),
                    LINEAR.equals(chosen) ? linearMetrics : holtMetrics);
        }
        if (!LINEAR.equals(mode) && !HOLT.equals(mode)) {
            throw new IllegalArgumentException("不支持的本地预测模型：" + requested);
        }
        Fit fit = fit(values, mode);
        return new Result(mode, label(mode), fit, forecast(fit, steps), backtest(values, mode));
    }

    /** 模型展示名，供 method_note 与前端评估卡使用。 */
    public static String label(String modelCode) {
        if (HOLT.equals(modelCode)) {
            return "Holt 阻尼趋势";
        }
        if (AUTO.equals(modelCode)) {
            return "回测自动选型";
        }
        return "OLS 线性趋势";
    }

    private static final String MIMO = "MIMO";

    private static String choose(Metrics linear, Metrics holt) {
        if (!holt.hasMetrics()) {
            return LINEAR;
        }
        if (!linear.hasMetrics()) {
            return HOLT;
        }
        if (Double.compare(holt.getMape(), linear.getMape()) < 0) {
            return HOLT;
        }
        if (Double.compare(holt.getMape(), linear.getMape()) == 0
                && Double.compare(holt.getMae(), linear.getMae()) < 0) {
            return HOLT;
        }
        return LINEAR;
    }

    private static Fit fit(double[] values, String modelCode) {
        return HOLT.equals(modelCode) ? fitHolt(values) : fitLinear(values);
    }

    private static double[] forecast(Fit fit, int steps) {
        double[] out = new double[steps];
        for (int h = 1; h <= steps; h++) {
            out[h - 1] = fit.predict(h);
        }
        return out;
    }

    // ---------------------------------------------------------------- linear

    private static Fit fitLinear(double[] values) {
        int n = values.length;
        double sumX = 0;
        double sumY = 0;
        double sumXY = 0;
        double sumXX = 0;
        for (int i = 0; i < n; i++) {
            sumX += i;
            sumY += values[i];
            sumXY += i * values[i];
            sumXX += (double) i * i;
        }
        double denom = n * sumXX - sumX * sumX;
        double slope = denom == 0 ? 0 : (n * sumXY - sumX * sumY) / denom;
        double intercept = (sumY - slope * sumX) / n;
        double sse = 0;
        for (int i = 0; i < n; i++) {
            double diff = values[i] - (intercept + slope * i);
            sse += diff * diff;
        }
        double std = n <= 2 ? 0 : Math.sqrt(sse / (n - 2));
        return new LinearFit(slope, intercept, std, n);
    }

    private static final class LinearFit implements Fit {
        private final double slope;
        private final double intercept;
        private final double residualStd;
        private final int size;

        LinearFit(double slope, double intercept, double residualStd, int size) {
            this.slope = slope;
            this.intercept = intercept;
            this.residualStd = residualStd;
            this.size = size;
        }

        @Override
        public double predict(int h) {
            return intercept + slope * (size - 1 + h);
        }

        @Override
        public double residualStd() {
            return residualStd;
        }

        @Override
        public String label() {
            return "linear-ols";
        }
    }

    // ------------------------------------------------------------------ holt

    private static Fit fitHolt(double[] values) {
        double bestSse = Double.MAX_VALUE;
        double bestAlpha = 0.4;
        double bestBeta = 0.1;
        double bestPhi = 0.95;
        double[] alphas = {0.2, 0.4, 0.6, 0.8};
        double[] betas = {0.05, 0.15, 0.3};
        double[] phis = {0.85, 0.95, 1.0};
        for (double alpha : alphas) {
            for (double beta : betas) {
                for (double phi : phis) {
                    double sse = holtSse(values, alpha, beta, phi);
                    if (sse < bestSse) {
                        bestSse = sse;
                        bestAlpha = alpha;
                        bestBeta = beta;
                        bestPhi = phi;
                    }
                }
            }
        }
        return holt(values, bestAlpha, bestBeta, bestPhi);
    }

    private static double holtSse(double[] values, double alpha, double beta, double phi) {
        double level = values[0];
        double trend = values.length > 1 ? values[1] - values[0] : 0;
        double sse = 0;
        for (int t = 1; t < values.length; t++) {
            double forecast = level + phi * trend;
            double error = values[t] - forecast;
            sse += error * error;
            double previous = level;
            level = alpha * values[t] + (1 - alpha) * forecast;
            trend = beta * (level - previous) + (1 - beta) * phi * trend;
        }
        return sse;
    }

    private static HoltFit holt(double[] values, double alpha, double beta, double phi) {
        double level = values[0];
        double trend = values.length > 1 ? values[1] - values[0] : 0;
        double sse = 0;
        int pairs = 0;
        for (int t = 1; t < values.length; t++) {
            double forecast = level + phi * trend;
            double error = values[t] - forecast;
            sse += error * error;
            pairs++;
            double previous = level;
            level = alpha * values[t] + (1 - alpha) * forecast;
            trend = beta * (level - previous) + (1 - beta) * phi * trend;
        }
        double std = pairs <= 1 ? 0 : Math.sqrt(sse / (pairs - 1));
        return new HoltFit(level, trend, phi, std);
    }

    private static final class HoltFit implements Fit {
        private final double level;
        private final double trend;
        private final double phi;
        private final double residualStd;

        HoltFit(double level, double trend, double phi, double residualStd) {
            this.level = level;
            this.trend = trend;
            this.phi = phi;
            this.residualStd = residualStd;
        }

        @Override
        public double predict(int h) {
            if (Math.abs(1 - phi) < 1e-9) {
                return level + h * trend;
            }
            double factor = phi * (1 - Math.pow(phi, h)) / (1 - phi);
            return level + factor * trend;
        }

        @Override
        public double residualStd() {
            return residualStd;
        }

        @Override
        public String label() {
            return "holt-damped";
        }
    }

    // -------------------------------------------------------------- backtest

    private static Metrics backtest(double[] values, String modelCode) {
        int n = values.length;
        int holdout = n >= 24 ? 6 : n >= 14 ? 4 : 2;
        if (n - holdout < 8) {
            return new Metrics(modelCode, 0, Double.NaN, Double.NaN, Double.NaN, 0, 0);
        }
        double[] train = new double[n - holdout];
        for (int i = 0; i < train.length; i++) {
            train[i] = values[i];
        }
        Fit fit = fit(train, modelCode);
        double absSum = 0;
        double actualSum = 0;
        double sqSum = 0;
        for (int h = 1; h <= holdout; h++) {
            double actual = values[train.length - 1 + h];
            double predicted = fit.predict(h);
            double error = Math.abs(actual - predicted);
            absSum += error;
            actualSum += Math.abs(actual);
            sqSum += error * error;
        }
        double mae = absSum / holdout;
        double rmse = Math.sqrt(sqSum / holdout);
        // 用加权绝对百分比误差（WAPE）而非逐期百分比均值：招聘量常为个位数，
        // 逐期 MAPE 会被接近 0 的实际值放大到几百上千个百分点，无法横向比较。
        double mape = actualSum > 1e-9 ? absSum / actualSum : Double.NaN;
        return new Metrics(modelCode, holdout, mape, mae, rmse, absSum, actualSum);
    }
}
