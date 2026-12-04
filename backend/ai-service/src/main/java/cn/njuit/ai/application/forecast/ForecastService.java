package cn.njuit.ai.application.forecast;

import cn.njuit.ai.domain.forecast.ForecastGate;
import cn.njuit.ai.domain.forecast.GateResult;
import cn.njuit.common.domain.ForecastHorizon;
import cn.njuit.ai.persistence.ForecastMapper;
import cn.njuit.ai.persistence.ForecastResultRow;
import cn.njuit.ai.persistence.ForecastSnapshotRow;
import cn.njuit.common.web.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * 预测：快照 → 计算 → 发布 → 复算 → 预警。
 *
 * <p>预测输入只取 {@code stat_result}（READY 快照），而该表由 data-service 通过
 * {@code v_eligible_job_skill} 统一过滤隔离数据后写入，因此隔离/待补全数据不会进入预测（INV-09、AC-24）。
 *
 * <p>实现来源：T034。
 *
 * <p>输入序列在发布前落 {@code forecast_input_series} 物理副本（INV-03），复算只读该副本；
 * 样本不足时拒绝发布（AC-13 / RSK-04）。
 */
@Service
public class ForecastService {

    /** 与 ForecastGate 默认样本阈值一致。 */
    private static final int MIN_SAMPLE = 30;

    private final ForecastMapper forecastMapper;
    private final ObjectMapper objectMapper;

    public ForecastService(ForecastMapper forecastMapper, ObjectMapper objectMapper) {
        this.forecastMapper = forecastMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ForecastPublishView publish(String entityType, Long entityId, String regionCode,
                                       int horizonYears, String modelCode, String modelVersion,
                                       LocalDate dataCutoff, Long operatorId) {
        Long modelId = forecastMapper.findModelId(modelCode, modelVersion);
        if (modelId == null) {
            throw new IllegalArgumentException("预测模型版本不存在：" + modelCode + "/" + modelVersion);
        }
        List<Map<String, Object>> history = forecastMapper.queryHistory(entityType, entityId, regionCode);
        String note = "线性趋势基线（Holt 简化）；样本 " + history.size()
                + " 期，样本不足 " + MIN_SAMPLE + " 期时只给趋势、不发布点估计";
        GateResult gate = new ForecastGate(MIN_SAMPLE)
                .evaluate(history.size(), ForecastHorizon.of(horizonYears), note);
        if (!gate.allowed()) {
            throw new IllegalStateException(ErrorCode.INSUFFICIENT_SAMPLE.name()
                    + "：样本不足 " + MIN_SAMPLE + " 期，拒绝发布");
        }

        double[] values = new double[history.size()];
        for (int i = 0; i < history.size(); i++) {
            values[i] = ((Number) history.get(i).get("metricValue")).doubleValue();
        }

        ForecastSnapshotRow snapshot = new ForecastSnapshotRow();
        snapshot.setSnapshotNo("FC" + LocalDate.now().toString().replace("-", "") + "-"
                + System.nanoTime() % 100000L);
        snapshot.setModelId(modelId);
        snapshot.setScopeJson(scopeJson(entityType, entityId, regionCode));
        snapshot.setHorizonYears(horizonYears);
        snapshot.setDataCutoffDate((dataCutoff == null ? LocalDate.now() : dataCutoff).toString());
        snapshot.setSourceBatchIdsJson(mergedBatches(entityType, entityId, regionCode));
        snapshot.setRowCount(values.length);
        snapshot.setSnapshotHash(sha256(values));
        snapshot.setMinSampleNote(note);
        snapshot.setCreatedBy(operatorId);
        forecastMapper.insertSnapshot(snapshot);

        for (int i = 0; i < history.size(); i++) {
            forecastMapper.insertSeries(snapshot.getId(), entityType, entityId, regionCode,
                    String.valueOf(history.get(i).get("period")), values[i], null);
        }

        Trend trend = fit(values);
        int lastYear = lastYear(history);
        List<Long> resultIds = new ArrayList<Long>();
        for (int k = 1; k <= horizonYears; k++) {
            int year = lastYear + k;
            double point = trend.predict(values.length - 1 + k);
            double halfWidth = Math.max(Math.abs(point) * 0.10, 1.0) + trend.residualStd() * 1.96;
            double lower = Math.max(0.0, point - halfWidth);
            double upper = point + halfWidth;

            ForecastResultRow row = new ForecastResultRow();
            row.setSnapshotId(snapshot.getId());
            row.setEntityType(entityType);
            row.setEntityId(entityId);
            row.setRegionCode(regionCode);
            row.setForecastYear(year);
            row.setValue(Double.valueOf(point));
            row.setLowerBound(Double.valueOf(lower));
            row.setUpperBound(Double.valueOf(upper));
            row.setMethodNote(note);
            row.setInsufficient(false);
            forecastMapper.insertResult(row);
            resultIds.add(row.getId());
        }

        forecastMapper.markPublished(snapshot.getId(), operatorId);
        createAlerts(entityType, entityId, regionCode, values[values.length - 1], trend, lastYear,
                horizonYears, resultIds);

        ForecastPublishView view = new ForecastPublishView();
        view.setSnapshotId(snapshot.getId());
        view.setSnapshotNo(snapshot.getSnapshotNo());
        view.setStatus("PUBLISHED");
        view.setModelVersion(modelCode + "/" + modelVersion);
        view.setRowCount(values.length);
        view.setHorizonYears(horizonYears);
        view.setResults(forecastMapper.findResults(snapshot.getId()));
        return view;
    }

    /** 读取已发布的预测快照与其结果（T054 排行与复算入口）。 */
    public ForecastPublishView load(Long snapshotId) {
        Map<String, Object> snapshot = forecastMapper.findSnapshot(snapshotId);
        if (snapshot == null) {
            throw new NoSuchElementException("预测快照不存在：" + snapshotId);
        }
        ForecastPublishView view = new ForecastPublishView();
        view.setSnapshotId(snapshotId);
        view.setSnapshotNo((String) snapshot.get("snapshotNo"));
        view.setStatus((String) snapshot.get("status"));
        view.setRowCount(snapshot.get("rowCount") == null ? 0 : ((Number) snapshot.get("rowCount")).intValue());
        view.setHorizonYears(snapshot.get("horizonYears") == null ? 0
                : ((Number) snapshot.get("horizonYears")).intValue());
        view.setResults(forecastMapper.findResults(snapshotId));
        return view;
    }

    @Transactional
    public Map<String, Object> recalc(Long snapshotId, Long operatorId) {
        List<Map<String, Object>> series = forecastMapper.findSeries(snapshotId);
        if (series.isEmpty()) {
            throw new IllegalArgumentException("快照没有输入序列，无法复算");
        }
        double[] values = new double[series.size()];
        for (int i = 0; i < series.size(); i++) {
            values[i] = ((Number) series.get(i).get("metricValue")).doubleValue();
        }
        Trend trend = fit(values);
        List<Map<String, Object>> results = forecastMapper.findResults(snapshotId);
        double maxDiff = 0.0;
        for (Map<String, Object> result : results) {
            int year = ((Number) result.get("forecastYear")).intValue();
            double recomputed = trend.predict(values.length - 1 + year - lastSeriesYear(series));
            double published = ((Number) result.get("value")).doubleValue();
            double diff = recomputed - published;
            forecastMapper.updateRecompute(((Number) result.get("id")).longValue(), recomputed, diff);
            maxDiff = Math.max(maxDiff, Math.abs(diff));
        }
        Map<String, Object> summary = new LinkedHashMap<String, Object>();
        summary.put("snapshotId", snapshotId);
        summary.put("rowCount", Integer.valueOf(values.length));
        summary.put("resultCount", Integer.valueOf(results.size()));
        summary.put("maxDiff", Double.valueOf(maxDiff));
        return summary;
    }

    private void createAlerts(String entityType, Long entityId, String regionCode, double lastValue,
                              Trend trend, int lastYear, int horizonYears, List<Long> resultIds) {
        double point = trend.predict(trend.size() - 1 + 1);
        double rate = lastValue == 0 ? 0 : (point - lastValue) / lastValue;
        String direction = rate >= 0 ? "UP" : "DOWN";
        double magnitude = Math.abs(rate);
        String threshold = "{\"rate\":0.20,\"sample\":30}";
        for (Long resultId : resultIds) {
            String basis = "模型 " + trend.getLabel() + " 基于截至 " + lastYear + " 年的 " + trend.size()
                    + " 期观测；预测增速 " + String.format("%.2f", Double.valueOf(rate * 100)) + "%"
                    + "，阈值 20%；结果 id=" + resultId;
            forecastMapper.insertAlert(rate >= 0.20 ? "SKILL_SURGE" : rate <= -0.20 ? "SKILL_DECLINE" : "SKILL_SURGE",
                    entityType, entityId, regionCode, direction, magnitude, threshold, basis, resultId);
        }
    }

    private Trend fit(double[] values) {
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
        double residual = 0;
        for (int i = 0; i < n; i++) {
            double diff = values[i] - (intercept + slope * i);
            residual += diff * diff;
        }
        double std = n <= 2 ? 0 : Math.sqrt(residual / (n - 2));
        return new Trend(slope, intercept, std, n, "linear-trend");
    }

    private int lastYear(List<Map<String, Object>> history) {
        return lastSeriesYear(history);
    }

    private int lastSeriesYear(List<Map<String, Object>> rows) {
        String period = String.valueOf(rows.get(rows.size() - 1).get("period"));
        return Integer.parseInt(period.substring(0, 4));
    }

    private String mergedBatches(String entityType, Long entityId, String regionCode) {
        Set<Long> ids = new LinkedHashSet<Long>();
        for (String json : forecastMapper.querySourceBatchJsons(entityType, entityId, regionCode)) {
            try {
                List<?> raw = objectMapper.readValue(json == null ? "[]" : json, List.class);
                for (Object item : raw) {
                    ids.add(Long.valueOf(String.valueOf(item)));
                }
            } catch (Exception ex) {
                throw new IllegalStateException("批次 JSON 解析失败：" + json, ex);
            }
        }
        List<Long> ordered = new ArrayList<Long>(ids);
        try {
            return objectMapper.writeValueAsString(ordered);
        } catch (Exception ex) {
            throw new IllegalStateException("批次序列化失败", ex);
        }
    }

    private String scopeJson(String entityType, Long entityId, String regionCode) {
        Map<String, Object> scope = new LinkedHashMap<String, Object>();
        scope.put("entityType", entityType);
        scope.put("entityId", entityId);
        scope.put("regionCode", regionCode);
        try {
            return objectMapper.writeValueAsString(scope);
        } catch (Exception ex) {
            throw new IllegalStateException("预测范围序列化失败", ex);
        }
    }

    private String sha256(double[] values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (double value : values) {
                sb.append(value).append(',');
            }
            byte[] hash = digest.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", Byte.valueOf(b)));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("快照摘要计算失败", ex);
        }
    }

    /** 线性趋势：预测值 = intercept + slope * x。 */
    private static final class Trend {
        private final double slope;
        private final double intercept;
        private final double residualStd;
        private final int size;
        private final String label;

        Trend(double slope, double intercept, double residualStd, int size, String label) {
            this.slope = slope;
            this.intercept = intercept;
            this.residualStd = residualStd;
            this.size = size;
            this.label = label;
        }

        double predict(double x) {
            return intercept + slope * x;
        }

        double residualStd() {
            return residualStd;
        }

        int size() {
            return size;
        }

        String getLabel() {
            return label;
        }
    }
}
