package cn.njuit.ai.application.forecast;

import cn.njuit.ai.domain.forecast.ForecastGate;
import cn.njuit.ai.domain.forecast.ForecastTrainer;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * 预测：快照 → 训练 → 发布 → 复算 → 预警。
 *
 * <p>预测输入只取 {@code stat_result}（READY 快照），而该表由 data-service 通过
 * {@code v_eligible_job_skill} 统一过滤隔离数据后写入，因此隔离/待补全数据不会进入预测（INV-09、AC-24）。
 *
 * <p>本地模型（LINEAR/HOLT/AUTO）先做留出回测再拟合全量样本，MAPE/MAE/RMSE 写入
 * {@code forecast_eval} 并回填模型目录，形成「训练 → 评估 → 再训练」的闭环（REQ-09）。
 *
 * <p>岗位/技能热度是逐月 Top 榜：岗位不在榜内的月份没有记录，不能补 0。因此
 * 岗位/技能按「可观测月份」训练，年度值表示未来 12 个月的热度合计，方法说明显式
 * 标注观测口径；区域为连续月度序列，口径见 POSTING_TREND。
 */
@Service
public class ForecastService {

    /** 本地模型要求的最小样本；与 ForecastGate 保持一致。 */
    private static final int LOCAL_MIN_SAMPLE = ForecastTrainer.LOCAL_MIN_SAMPLE;
    /** 大模型分析只要求 12 期，但样本不足时仍显式标注仅供参考。 */
    private static final int MIMO_MIN_SAMPLE = 12;
    /** 批量预测的默认预警阈值；请求可覆盖，≤0 表示不产生预警。 */
    private static final double DEFAULT_ALERT_RATE = 0.20;
    private static final int BATCH_MIN_PERIODS = ForecastTrainer.MIN_OBSERVED;
    private static final int BATCH_TOP_N = 20;
    private static final int BATCH_MAX_N = 50;
    /** MiMo 是逐对象云端调用（30s 超时），批量上限收紧，避免一次请求拖到几分钟。 */
    private static final int MIMO_BATCH_MAX = 5;

    private static final String LINEAR = ForecastTrainer.LINEAR;
    private static final String MIMO = "MIMO";

    private final ForecastMapper forecastMapper;
    private final ObjectMapper objectMapper;
    private final MimoForecastClient mimoForecastClient;

    public ForecastService(ForecastMapper forecastMapper, ObjectMapper objectMapper,
                           MimoForecastClient mimoForecastClient) {
        this.forecastMapper = forecastMapper;
        this.objectMapper = objectMapper;
        this.mimoForecastClient = mimoForecastClient;
    }

    /** 模型目录：用户可见、可选择、可判断是否可用。 */
    public List<ForecastModelView> models() {
        List<ForecastModelView> views = new ArrayList<ForecastModelView>();
        for (Map<String, Object> row : forecastMapper.findModels()) {
            String code = String.valueOf(row.get("modelCode"));
            boolean mimo = MIMO.equals(code);
            ForecastModelView view = new ForecastModelView();
            view.setId(((Number) row.get("id")).longValue());
            view.setModelCode(code);
            view.setModelVersion(String.valueOf(row.get("modelVersion")));
            view.setModelName(String.valueOf(row.get("modelName")));
            view.setAlgorithm(String.valueOf(row.get("algorithm")));
            view.setNote(row.get("note") == null ? "" : String.valueOf(row.get("note")));
            view.setProvider(mimo ? "MIMO" : "LOCAL");
            view.setMinSample(mimo ? MIMO_MIN_SAMPLE : LOCAL_MIN_SAMPLE);
            boolean available = !mimo || mimoForecastClient.available();
            view.setAvailable(available);
            if (!available) {
                view.setUnavailableReason("未配置 MIMO_API_KEY，无法调用 MiMo 预测分析");
            }
            views.add(view);
        }
        return views;
    }

    /** 快照列表：供前端下拉选择，按 id 倒序。 */
    public List<ForecastSnapshotSummary> snapshots() {
        return snapshots(null, null, null, 200);
    }

    /** 快照管理列表：维度/状态/关键词筛选；DELETED 可见但由前端区分。 */
    public List<ForecastSnapshotSummary> snapshots(String entityType, String status, String keyword, int limit) {
        int bounded = Math.max(1, Math.min(limit, 500));
        return forecastMapper.findSnapshotSummaries(emptyToNull(entityType), emptyToNull(status),
                emptyToNull(keyword), bounded);
    }

    /** 人工备注名；空串表示清除备注。 */
    public ForecastSnapshotSummary rename(Long snapshotId, String label) {
        Map<String, Object> snapshot = requireSnapshot(snapshotId);
        Object currentStatus = snapshot.get("status");
        if ("DELETED".equals(String.valueOf(currentStatus))) {
            throw new IllegalArgumentException("已删除的快照不能再改名");
        }
        String normalized = label == null ? null : label.trim();
        if (normalized != null && normalized.length() > 120) {
            throw new IllegalArgumentException("备注名不能超过 120 个字符");
        }
        int updated = forecastMapper.renameSnapshot(snapshotId, normalized == null || normalized.isEmpty() ? null : normalized);
        if (updated == 0) {
            throw new NoSuchElementException("预测快照不存在：" + snapshotId);
        }
        return forecastMapper.findSnapshotSummaries(null, null, null, 500).stream()
                .filter(item -> snapshotId.equals(item.getSnapshotId()))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("预测快照不存在：" + snapshotId));
    }

    /**
     * 逻辑删除（INV-06）：快照置 DELETED、结果置 INVALID、未关闭预警置 CLOSED，
     * 输入序列与结果行保留，仍可追溯；不物理删除任何预测数据。
     */
    @Transactional
    public void delete(Long snapshotId, Long operatorId) {
        Map<String, Object> snapshot = requireSnapshot(snapshotId);
        if ("DELETED".equals(String.valueOf(snapshot.get("status")))) {
            throw new IllegalArgumentException("该快照已删除");
        }
        int updated = forecastMapper.markSnapshotDeleted(snapshotId, operatorId);
        if (updated == 0) {
            throw new IllegalArgumentException("该快照已删除");
        }
        forecastMapper.invalidateResults(snapshotId);
        forecastMapper.closeAlertsForSnapshot(snapshotId, operatorId, "快照已删除");
    }

    private Map<String, Object> requireSnapshot(Long snapshotId) {
        Map<String, Object> snapshot = forecastMapper.findSnapshot(snapshotId);
        if (snapshot == null) {
            throw new NoSuchElementException("预测快照不存在：" + snapshotId);
        }
        return snapshot;
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    /** 候选实体：岗位/技能跨城市汇总，区域按 region_code；按最新热度降序。 */
    public List<ForecastCandidateView> candidates(String entityType, int limit) {
        return candidates(entityType, limit, null, null);
    }

    /**
     * 区域候选可按省份/城市收窄：city 优先（精确到市），只选省份时取省级合计行。
     * 岗位/技能本身已跨城市汇总，忽略这两个参数。
     */
    public List<ForecastCandidateView> candidates(String entityType, int limit, String province, String city) {
        int bounded = Math.max(1, Math.min(limit <= 0 ? BATCH_TOP_N : limit, BATCH_MAX_N));
        List<Map<String, Object>> rows;
        if ("JOB".equals(entityType)) {
            rows = forecastMapper.findJobCandidates(bounded, BATCH_MIN_PERIODS);
        } else if ("SKILL".equals(entityType)) {
            rows = forecastMapper.findSkillCandidates(bounded, BATCH_MIN_PERIODS);
        } else if ("REGION".equals(entityType)) {
            rows = forecastMapper.findRegionCandidates(bounded, BATCH_MIN_PERIODS, province, city);
        } else {
            throw new IllegalArgumentException("不支持的预测对象：" + entityType);
        }
        List<ForecastCandidateView> views = new ArrayList<ForecastCandidateView>();
        for (Map<String, Object> row : rows) {
            ForecastCandidateView view = new ForecastCandidateView();
            view.setEntityType(entityType);
            view.setEntityId(((Number) row.get("entityId")).longValue());
            view.setEntityName(String.valueOf(row.get("entityName")));
            view.setObservedPeriods(((Number) row.get("observedPeriods")).intValue());
            view.setLastPeriod(String.valueOf(row.get("lastPeriod")));
            view.setLastValue(((Number) row.get("lastValue")).doubleValue());
            views.add(view);
        }
        return views;
    }

    @Transactional
    public ForecastPublishView publish(String entityType, Long entityId, String regionCode,
                                       int horizonYears, String modelCode, String modelVersion,
                                       LocalDate dataCutoff, Long operatorId) {
        String type = normalizeEntityType(entityType);
        Long id = "REGION".equals(type) ? Long.valueOf(0) : entityId;
        if (id == null) {
            throw new IllegalArgumentException("缺少预测对象 ID");
        }
        if (horizonYears < 1 || horizonYears > 2) {
            throw new IllegalArgumentException("预测年限只支持 1–2 年");
        }
        Map<String, Object> model = requireModel(modelCode, modelVersion);
        String code = String.valueOf(model.get("modelCode"));
        String modelName = String.valueOf(model.get("modelName"));
        Long modelId = ((Number) model.get("id")).longValue();

        List<Map<String, Object>> history = forecastMapper.queryHistory(type, id, regionCode, metricCode(type));
        if (history.isEmpty()) {
            throw new IllegalStateException(ErrorCode.INSUFFICIENT_SAMPLE.name()
                    + "：该对象没有可用的统计序列");
        }
        int minSample = MIMO.equals(code) ? MIMO_MIN_SAMPLE : LOCAL_MIN_SAMPLE;
        String gateNote = MIMO.equals(code)
                ? "MiMo 大模型分析；样本 " + history.size() + " 期"
                : "本地 " + ForecastTrainer.label(code) + "；样本 " + history.size() + " 期";
        GateResult gate = new ForecastGate(minSample)
                .evaluate(history.size(), ForecastHorizon.of(horizonYears), gateNote);
        if (!gate.allowed()) {
            throw new IllegalStateException(ErrorCode.INSUFFICIENT_SAMPLE.name()
                    + "：样本不足 " + minSample + " 期，拒绝发布");
        }

        double[] values = values(history);
        String scope = scopeJson(type, id, regionCode, "SINGLE", 1, code);
        ForecastSnapshotRow snapshot = newSnapshot(type, id, regionCode, scope, modelId,
                horizonYears, values, gateNote, dataCutoff, operatorId);
        forecastMapper.insertSnapshot(snapshot);
        insertSeries(snapshot.getId(), type, id, regionCode, history, values);

        List<TrainPoint> points;
        String methodNote;
        String analysis = null;
        ForecastEvaluationView evaluation = null;
        if (MIMO.equals(code)) {
            MimoForecastClient.Result ai = mimoForecastClient.forecast(
                    new MimoForecastClient.Request(type, id, regionCode, horizonYears, history));
            if (ai == null || ai.getPoints() == null || ai.getPoints().isEmpty()) {
                throw new AiUnavailableException("MiMo 预测没有返回结果");
            }
            points = new ArrayList<TrainPoint>();
            for (MimoForecastClient.Point point : ai.getPoints()) {
                points.add(new TrainPoint(point.getYear(), point.getValue(), point.getLower(),
                        point.getUpper(), false));
            }
            analysis = ai.getAnalysis();
            methodNote = ai.getMethodNote() == null || ai.getMethodNote().trim().isEmpty()
                    ? "MiMo 结构化预测" : ai.getMethodNote();
            if (analysis != null && !analysis.trim().isEmpty()) {
                forecastMapper.updateAnalysis(snapshot.getId(), analysis);
            }
        } else {
            ForecastTrainer.Result trained = ForecastTrainer.train(values, code, horizonYears);
            points = annualPoints(trained, lastYear(history), horizonYears, type, false);
            methodNote = methodNote(trained, type, values.length, false);
            evaluation = evaluationOf(trained, 1);
            persistEvaluation(snapshot.getId(), modelId, evaluation, operatorId);
        }

        List<ForecastResultRow> results = insertResults(snapshot.getId(), type, id, regionCode, points, methodNote);
        forecastMapper.markPublished(snapshot.getId(), operatorId);
        List<Map<String, Object>> resultRows = forecastMapper.findResults(snapshot.getId());

        String displayName = resultRows.isEmpty()
                ? entityDisplayName(type, id, regionCode) : String.valueOf(resultRows.get(0).get("entityName"));
        List<ForecastRankingRow> ranking = new ArrayList<ForecastRankingRow>();
        ForecastRankingRow row = rankingRow(type, id, regionCode, displayName,
                history.size(), String.valueOf(history.get(history.size() - 1).get("period")),
                values[values.length - 1], trailingAnnualized(values, type), points.get(0), methodNote);
        ranking.add(row);
        if (analysis == null) {
            createAlerts(ranking, modelName + " " + modelCode + "/" + modelVersion,
                    DEFAULT_ALERT_RATE, results);
        }

        ForecastPublishView view = new ForecastPublishView();
        view.setSnapshotId(snapshot.getId());
        view.setSnapshotNo(snapshot.getSnapshotNo());
        view.setStatus("PUBLISHED");
        view.setModelVersion(modelCode + "/" + modelVersion);
        view.setModelName(modelName);
        view.setAnalysis(analysis);
        view.setRowCount(values.length);
        view.setHorizonYears(horizonYears);
        view.setEntityType(type);
        view.setRegionCode(regionCode);
        view.setDataCutoff(snapshot.getDataCutoffDate());
        view.setResults(resultRows);
        view.setHistory(forecastMapper.findSeriesForEntity(snapshot.getId(), type, id, regionCode));
        view.setRanking(ranking);
        view.setEvaluation(evaluation);
        view.setAdvice(buildAdvice(snapshot.getId(), type, modelCode + "/" + modelVersion, ranking, evaluation));
        return view;
    }

    /**
     * 批量预测：一次训练 Top N 个对象，输出排行、评估与预警。
     *
     * <p>批量不拒绝低样本对象：可观测月份 ≥12 的照常训练并标 insufficient_flag，
     * 让用户看到「哪些岗位/技能数据不足」；&lt;12 的直接跳过并计入 skipped。
     */
    @Transactional
    public ForecastPublishView publishBatch(String entityType, String regionCode, int horizonYears,
                                            String modelCode, String modelVersion, int topN,
                                            double alertThreshold, LocalDate dataCutoff, Long operatorId) {
        return publishBatch(entityType, regionCode, null, null, horizonYears, modelCode, modelVersion,
                topN, alertThreshold, dataCutoff, operatorId);
    }

    /**
     * 区域批量可按省份/城市收窄范围（city 优先）；快照 scope 记录实际范围，
     * 这样「江苏省批量」与「全国批量」在历史快照里不会混淆。
     */
    @Transactional
    public ForecastPublishView publishBatch(String entityType, String regionCode, String province, String city,
                                            int horizonYears, String modelCode, String modelVersion, int topN,
                                            double alertThreshold, LocalDate dataCutoff, Long operatorId) {
        String type = normalizeEntityType(entityType);
        if (horizonYears < 1 || horizonYears > 2) {
            throw new IllegalArgumentException("预测年限只支持 1–2 年");
        }
        Map<String, Object> model = requireModel(modelCode, modelVersion);
        String code = String.valueOf(model.get("modelCode"));
        boolean mimo = MIMO.equals(code);
        if (mimo && !mimoForecastClient.available()) {
            throw new AiUnavailableException("MIMO_API_KEY 未配置，无法使用 MiMo 预测");
        }
        Long modelId = ((Number) model.get("id")).longValue();
        int maxBatch = mimo ? MIMO_BATCH_MAX : BATCH_MAX_N;
        int bounded = Math.max(1, Math.min(topN <= 0 ? BATCH_TOP_N : topN, maxBatch));
        List<ForecastCandidateView> candidates = candidates(type, bounded, province, city);
        if (candidates.isEmpty()) {
            throw new IllegalStateException(ErrorCode.INSUFFICIENT_SAMPLE.name()
                    + "：没有可观测月份 ≥" + BATCH_MIN_PERIODS + " 的候选对象");
        }
        String scopeRegion = city != null && !city.isEmpty() ? city
                : (province != null && !province.isEmpty() ? province : regionCode);

        List<EntitySeries> seriesList = new ArrayList<EntitySeries>();
        int skipped = 0;
        for (ForecastCandidateView candidate : candidates) {
            String entityRegion = "REGION".equals(type)
                    ? candidate.getEntityName() : (regionCode == null ? "" : regionCode);
            List<Map<String, Object>> history = "REGION".equals(type)
                    ? forecastMapper.queryHistory(type, 0L, candidate.getEntityName(), metricCode(type))
                    : forecastMapper.queryHistoryAcrossRegions(type, candidate.getEntityId(), metricCode(type));
            if (history.size() < BATCH_MIN_PERIODS) {
                skipped++;
                continue;
            }
            seriesList.add(new EntitySeries(candidate.getEntityId(), candidate.getEntityName(),
                    entityRegion, history, values(history)));
        }
        if (seriesList.isEmpty()) {
            throw new IllegalStateException(ErrorCode.INSUFFICIENT_SAMPLE.name()
                    + "：候选对象样本不足，无法批量预测");
        }

        String scope = scopeJson(type, 0L, scopeRegion, "BATCH", bounded, code);
        double[] allValues = concat(seriesList);
        ForecastSnapshotRow snapshot = newSnapshot(type, 0L, scopeRegion, scope, modelId,
                horizonYears, allValues,
                "批量预测 " + seriesList.size() + " 个对象；候选 " + candidates.size() + "，跳过 " + skipped,
                dataCutoff, operatorId);
        forecastMapper.insertSnapshot(snapshot);
        for (EntitySeries series : seriesList) {
            insertSeries(snapshot.getId(), type, series.entityId, series.regionCode, series.history, series.values);
        }

        List<ForecastRankingRow> ranking = new ArrayList<ForecastRankingRow>();
        // 只有样本充足的对象参与模型评估：低样本对象只给趋势参考，
        // 把它们的误差计入 MAPE 会放大成没有决策意义的百分比。
        List<ForecastTrainer.Result> evaluable = new ArrayList<ForecastTrainer.Result>();
        List<ForecastResultRow> allResults = new ArrayList<ForecastResultRow>();
        int insufficient = 0;
        String aiAnalysis = null;
        for (EntitySeries series : seriesList) {
            List<TrainPoint> points;
            String note;
            if (mimo) {
                MimoForecastClient.Result ai = mimoForecastClient.forecast(
                        new MimoForecastClient.Request(type, series.entityId, series.regionCode,
                                horizonYears, series.history));
                if (ai == null || ai.getPoints() == null || ai.getPoints().isEmpty()) {
                    throw new AiUnavailableException("MiMo 预测没有返回结果：" + series.entityName);
                }
                points = new ArrayList<TrainPoint>();
                for (MimoForecastClient.Point point : ai.getPoints()) {
                    points.add(new TrainPoint(point.getYear(), point.getValue(), point.getLower(),
                            point.getUpper(), false));
                }
                note = ai.getMethodNote() == null || ai.getMethodNote().trim().isEmpty()
                        ? "MiMo 结构化预测" : ai.getMethodNote();
                if (aiAnalysis == null && ai.getAnalysis() != null && !ai.getAnalysis().trim().isEmpty()) {
                    aiAnalysis = ai.getAnalysis();
                }
            } else {
                boolean lowSample = series.values.length < LOCAL_MIN_SAMPLE;
                if (lowSample) {
                    insufficient++;
                }
                String trainCode = lowSample ? LINEAR : code;
                ForecastTrainer.Result result = ForecastTrainer.train(series.values, trainCode, horizonYears);
                if (!lowSample) {
                    evaluable.add(result);
                }
                points = annualPoints(result, lastYear(series.history), horizonYears, type, lowSample);
                note = methodNote(result, type, series.values.length, lowSample);
            }
            List<ForecastResultRow> rows = insertResults(snapshot.getId(), type, series.entityId,
                    series.regionCode, points, note);
            allResults.addAll(rows);
            ranking.add(rankingRow(type, series.entityId, series.regionCode, series.entityName,
                    series.values.length,
                    String.valueOf(series.history.get(series.history.size() - 1).get("period")),
                    series.values[series.values.length - 1],
                    trailingAnnualized(series.values, type), points.get(0), note));
        }
        forecastMapper.markPublished(snapshot.getId(), operatorId);
        Collections.sort(ranking, new Comparator<ForecastRankingRow>() {
            @Override
            public int compare(ForecastRankingRow left, ForecastRankingRow right) {
                return Double.compare(right.getForecastValue(), left.getForecastValue());
            }
        });
        for (int i = 0; i < ranking.size(); i++) {
            ranking.get(i).setRank(i + 1);
        }

        ForecastEvaluationView evaluation = mimo ? null : aggregateEvaluation(evaluable, seriesList.size(), code);
        if (evaluation != null) {
            persistEvaluation(snapshot.getId(), modelId, evaluation, operatorId);
        }
        int alerts = mimo ? 0 : createAlerts(ranking, ForecastTrainer.label(code), alertThreshold, allResults);
        String batchAnalysis = "批量预测 " + seriesList.size() + " 个对象，样本不足 " + insufficient
                + " 个；生成预警 " + alerts + " 条"
                + (skipped > 0 ? "；跳过 " + skipped + " 个低样本对象" : "")
                + (mimo && aiAnalysis != null ? "。MiMo 分析：" + aiAnalysis : "");
        if (mimo && aiAnalysis != null) {
            forecastMapper.updateAnalysis(snapshot.getId(), batchAnalysis);
        }

        ForecastPublishView view = new ForecastPublishView();
        view.setSnapshotId(snapshot.getId());
        view.setSnapshotNo(snapshot.getSnapshotNo());
        view.setStatus("PUBLISHED");
        view.setModelVersion(modelCode + "/" + modelVersion);
        view.setModelName(String.valueOf(model.get("modelName")));
        view.setAnalysis(batchAnalysis);
        view.setRowCount(allValues.length);
        view.setHorizonYears(horizonYears);
        view.setEntityType(type);
        view.setRegionCode(scopeRegion);
        view.setDataCutoff(snapshot.getDataCutoffDate());
        view.setResults(forecastMapper.findResults(snapshot.getId()));
        view.setRanking(ranking);
        view.setEvaluation(evaluation);
        view.setAdvice(buildAdvice(snapshot.getId(), type, modelCode + "/" + modelVersion, ranking, evaluation));
        return view;
    }

    /** 最新一条已发布预测结果，供 data-service 生成年度建议时取依据。 */
    public Long latestPublishedId() {
        return forecastMapper.findLatestPublishedId();
    }

    /** 读取已发布的预测快照、排行与评估。 */
    public ForecastPublishView load(Long snapshotId) {
        Map<String, Object> snapshot = forecastMapper.findSnapshot(snapshotId);
        if (snapshot == null) {
            throw new NoSuchElementException("预测快照不存在：" + snapshotId);
        }
        if ("DELETED".equals(String.valueOf(snapshot.get("status")))) {
            throw new NoSuchElementException("预测快照已删除：" + snapshotId);
        }
        Map<?, ?> scope = parseScope(snapshot.get("scopeJson"));
        String entityType = scope.get("entityType") == null ? "REGION" : String.valueOf(scope.get("entityType"));
        String regionCode = scope.get("regionCode") == null ? "" : String.valueOf(scope.get("regionCode"));
        Object scopeEntityId = scope.get("entityId");
        Long entityId = scopeEntityId == null ? Long.valueOf(0)
                : Long.valueOf(String.valueOf(scopeEntityId));

        ForecastPublishView view = new ForecastPublishView();
        view.setSnapshotId(snapshotId);
        view.setSnapshotNo(String.valueOf(snapshot.get("snapshotNo")));
        view.setStatus(String.valueOf(snapshot.get("status")));
        Object modelCode = snapshot.get("modelCode");
        Object modelVersion = snapshot.get("modelVersion");
        if (modelCode != null && modelVersion != null) {
            view.setModelVersion(modelCode + "/" + modelVersion);
        }
        if (snapshot.get("modelName") != null) {
            view.setModelName(String.valueOf(snapshot.get("modelName")));
        }
        if (snapshot.get("analysisNote") != null) {
            view.setAnalysis(String.valueOf(snapshot.get("analysisNote")));
        }
        view.setRowCount(snapshot.get("rowCount") == null ? 0 : ((Number) snapshot.get("rowCount")).intValue());
        view.setHorizonYears(snapshot.get("horizonYears") == null ? 0
                : ((Number) snapshot.get("horizonYears")).intValue());
        view.setEntityType(entityType);
        view.setRegionCode(regionCode);
        view.setResults(forecastMapper.findResults(snapshotId));
        view.setRanking(buildRanking(snapshotId, view.getResults()));
        view.setEvaluation(loadEvaluation(snapshotId, snapshot));
        view.setAdvice(buildAdvice(snapshotId, entityType, view.getModelVersion(), view.getRanking(), view.getEvaluation()));
        if ("SINGLE".equals(String.valueOf(scope.get("mode")))) {
            view.setHistory(forecastMapper.findSeriesForEntity(snapshotId, entityType, entityId, regionCode));
        }
        return view;
    }

    /** 单实体历史序列：点击排行行时按需加载，用于趋势图。 */
    public List<Map<String, Object>> loadSeries(Long snapshotId, String entityType, Long entityId,
                                                String regionCode) {
        return forecastMapper.findSeriesForEntity(snapshotId, entityType, entityId, regionCode);
    }

    @Transactional
    public Map<String, Object> recalc(Long snapshotId, Long operatorId) {
        List<Map<String, Object>> series = forecastMapper.findSeries(snapshotId);
        if (series.isEmpty()) {
            throw new IllegalArgumentException("快照没有输入序列，无法复算");
        }
        Map<String, Object> snapshot = forecastMapper.findSnapshot(snapshotId);
        if (snapshot != null && "DELETED".equals(String.valueOf(snapshot.get("status")))) {
            throw new IllegalArgumentException("该快照已删除，不能复算");
        }
        Map<?, ?> scope = parseScope(snapshot == null ? null : snapshot.get("scopeJson"));
        String modelCode = snapshot == null || snapshot.get("modelCode") == null
                ? LINEAR : String.valueOf(snapshot.get("modelCode"));
        String entityType = scope.get("entityType") == null ? "REGION" : String.valueOf(scope.get("entityType"));
        int horizonYears = snapshot.get("horizonYears") == null ? 1
                : ((Number) snapshot.get("horizonYears")).intValue();
        List<Map<String, Object>> results = forecastMapper.findResults(snapshotId);
        double maxDiff = 0.0;
        if (MIMO.equals(modelCode)) {
            if ("BATCH".equals(String.valueOf(scope.get("mode")))) {
                throw new IllegalArgumentException("MiMo 批量快照不支持整批复算，请重新发起批量预测");
            }
            Object scopeEntityId = scope.get("entityId");
            if (scopeEntityId == null) {
                throw new IllegalArgumentException("MiMo 快照缺少预测对象，无法复算");
            }
            Long entityId = Long.valueOf(String.valueOf(scopeEntityId));
            String regionCode = String.valueOf(scope.get("regionCode"));
            MimoForecastClient.Result ai = mimoForecastClient.forecast(
                    new MimoForecastClient.Request(entityType, entityId, regionCode, horizonYears, series));
            Map<Integer, MimoForecastClient.Point> byYear = new LinkedHashMap<Integer, MimoForecastClient.Point>();
            if (ai != null && ai.getPoints() != null) {
                for (MimoForecastClient.Point point : ai.getPoints()) {
                    byYear.put(Integer.valueOf(point.getYear()), point);
                }
            }
            for (Map<String, Object> result : results) {
                int year = ((Number) result.get("forecastYear")).intValue();
                MimoForecastClient.Point point = byYear.get(Integer.valueOf(year));
                if (point == null) {
                    throw new AiUnavailableException("MiMo 复算缺少 " + year + " 年结果");
                }
                double published = ((Number) result.get("value")).doubleValue();
                double diff = point.getValue() - published;
                forecastMapper.updateRecompute(((Number) result.get("id")).longValue(), point.getValue(), diff);
                maxDiff = Math.max(maxDiff, Math.abs(diff));
            }
        } else {
            Map<String, List<Map<String, Object>>> grouped = groupSeries(series);
            Map<String, Long> resultFirstYear = new LinkedHashMap<String, Long>();
            for (Map<String, Object> result : results) {
                String key = entityKey(String.valueOf(result.get("entityType")),
                        ((Number) result.get("entityId")).longValue(),
                        String.valueOf(result.get("regionCode")));
                if (!resultFirstYear.containsKey(key)) {
                    resultFirstYear.put(key, ((Number) result.get("id")).longValue());
                }
            }
            for (Map.Entry<String, List<Map<String, Object>>> entry : grouped.entrySet()) {
                List<Map<String, Object>> rows = entry.getValue();
                double[] values = values(rows);
                ForecastTrainer.Result trained = ForecastTrainer.train(values, modelCode, horizonYears);
                List<TrainPoint> points = annualPoints(trained, lastYear(rows), horizonYears, entityType,
                        values.length < LOCAL_MIN_SAMPLE);
                Map<Integer, Double> byYear = new LinkedHashMap<Integer, Double>();
                for (TrainPoint point : points) {
                    byYear.put(Integer.valueOf(point.year), Double.valueOf(point.value));
                }
                for (Map<String, Object> result : results) {
                    String key = entityKey(String.valueOf(result.get("entityType")),
                            ((Number) result.get("entityId")).longValue(),
                            String.valueOf(result.get("regionCode")));
                    if (!key.equals(entry.getKey())) {
                        continue;
                    }
                    int year = ((Number) result.get("forecastYear")).intValue();
                    Double recomputedValue = byYear.get(Integer.valueOf(year));
                    if (recomputedValue == null) {
                        continue;
                    }
                    double published = ((Number) result.get("value")).doubleValue();
                    double diff = recomputedValue.doubleValue() - published;
                    forecastMapper.updateRecompute(((Number) result.get("id")).longValue(),
                            recomputedValue.doubleValue(), diff);
                    maxDiff = Math.max(maxDiff, Math.abs(diff));
                }
            }
        }
        Map<String, Object> summary = new LinkedHashMap<String, Object>();
        summary.put("snapshotId", snapshotId);
        summary.put("rowCount", Integer.valueOf(series.size()));
        summary.put("resultCount", Integer.valueOf(results.size()));
        summary.put("maxDiff", Double.valueOf(maxDiff));
        return summary;
    }

    // ------------------------------------------------------------- internals

    private Map<String, Object> requireModel(String modelCode, String modelVersion) {
        if (modelCode == null || modelCode.trim().isEmpty()) {
            throw new IllegalArgumentException("请选择预测模型");
        }
        Map<String, Object> model = forecastMapper.findModel(modelCode, modelVersion);
        if (model == null) {
            throw new IllegalArgumentException("预测模型版本不存在：" + modelCode + "/" + modelVersion);
        }
        return model;
    }

    private String normalizeEntityType(String entityType) {
        String type = entityType == null ? "" : entityType.trim().toUpperCase();
        if (!"JOB".equals(type) && !"SKILL".equals(type) && !"REGION".equals(type)) {
            throw new IllegalArgumentException("预测对象只支持 JOB/SKILL/REGION，实际 " + entityType);
        }
        return type;
    }

    private String metricCode(String entityType) {
        if ("JOB".equals(entityType)) {
            return "JOB_HEAT";
        }
        if ("SKILL".equals(entityType)) {
            return "SKILL_HEAT";
        }
        return "POSTING_TREND";
    }

    private double[] values(List<Map<String, Object>> history) {
        double[] values = new double[history.size()];
        for (int i = 0; i < history.size(); i++) {
            Object raw = history.get(i).get("metricValue");
            values[i] = raw == null ? 0.0 : ((Number) raw).doubleValue();
        }
        return values;
    }

    private double[] concat(List<EntitySeries> seriesList) {
        int size = 0;
        for (EntitySeries series : seriesList) {
            size += series.values.length;
        }
        double[] out = new double[size];
        int offset = 0;
        for (EntitySeries series : seriesList) {
            System.arraycopy(series.values, 0, out, offset, series.values.length);
            offset += series.values.length;
        }
        return out;
    }

    private ForecastSnapshotRow newSnapshot(String entityType, Long entityId, String regionCode, String scope,
                                            Long modelId, int horizonYears, double[] values, String note,
                                            LocalDate dataCutoff, Long operatorId) {
        ForecastSnapshotRow snapshot = new ForecastSnapshotRow();
        snapshot.setSnapshotNo("FC" + LocalDate.now().toString().replace("-", "") + "-"
                + System.nanoTime() % 1000000L);
        snapshot.setModelId(modelId);
        snapshot.setScopeJson(scope);
        snapshot.setHorizonYears(horizonYears);
        snapshot.setDataCutoffDate((dataCutoff == null ? LocalDate.now() : dataCutoff).toString());
        snapshot.setSourceBatchIdsJson(mergedBatches(entityType, entityId, regionCode));
        snapshot.setRowCount(values.length);
        snapshot.setSnapshotHash(sha256(values));
        snapshot.setMinSampleNote(note);
        snapshot.setCreatedBy(operatorId == null ? Long.valueOf(0) : operatorId);
        return snapshot;
    }

    private void insertSeries(Long snapshotId, String entityType, Long entityId, String regionCode,
                              List<Map<String, Object>> history, double[] values) {
        for (int i = 0; i < history.size(); i++) {
            forecastMapper.insertSeries(snapshotId, entityType, entityId, regionCode,
                    String.valueOf(history.get(i).get("period")), values[i], null);
        }
    }

    private List<TrainPoint> annualPoints(ForecastTrainer.Result trained, int lastYear,
                                          int horizonYears, String entityType, boolean insufficient) {
        double[] monthly = trained.getMonthly();
        double residual = trained.getFit().residualStd();
        List<TrainPoint> points = new ArrayList<TrainPoint>();
        for (int k = 1; k <= horizonYears; k++) {
            double annual = 0.0;
            for (int m = (k - 1) * 12; m < k * 12; m++) {
                annual += monthly[m];
            }
            double sd = residual * Math.sqrt(12.0) * (1.0 + 0.10 * (k - 1));
            double half = Math.max(1.96 * sd, annual * 0.05);
            // 预测年值不能为负；区间必须包住 0 截断后的值，否则会触发 ck_forecast_interval。
            double value = Math.max(0.0, annual);
            double lower = Math.max(0.0, Math.min(value, annual - half));
            double upper = Math.max(value, annual + half);
            points.add(new TrainPoint(lastYear + k, value, lower, upper, insufficient));
        }
        return points;
    }

    private ForecastRankingRow rankingRow(String entityType, Long entityId, String regionCode,
                                          String entityName, int observedPeriods, String lastPeriod,
                                          double lastValue, double lastAnnualized, TrainPoint first,
                                          String note) {
        ForecastRankingRow row = new ForecastRankingRow();
        row.setEntityType(entityType);
        row.setEntityId(entityId);
        row.setRegionCode(regionCode);
        row.setEntityName(entityName);
        row.setObservedPeriods(observedPeriods);
        row.setLastPeriod(lastPeriod);
        row.setLastValue(round(lastValue));
        row.setLastAnnualized(round(lastAnnualized));
        row.setForecastYear(first.year);
        row.setForecastValue(round(first.value));
        row.setLowerBound(round(first.lower));
        row.setUpperBound(round(first.upper));
        row.setGrowthRate(round(lastAnnualized == 0 ? 0.0 : (first.value - lastAnnualized) / lastAnnualized));
        row.setInsufficientFlag(first.insufficient || observedPeriods < LOCAL_MIN_SAMPLE);
        row.setMethodNote(note);
        return row;
    }

    /** 从已存结果回排行：用快照输入序列补齐基期、样本数与增速，供历史快照也看得到排行。 */
    private List<ForecastRankingRow> buildRanking(Long snapshotId, List<Map<String, Object>> results) {
        Map<String, ForecastRankingRow> byEntity = new LinkedHashMap<String, ForecastRankingRow>();
        for (Map<String, Object> result : results) {
            String key = entityKey(String.valueOf(result.get("entityType")),
                    ((Number) result.get("entityId")).longValue(),
                    String.valueOf(result.get("regionCode")));
            ForecastRankingRow row = byEntity.get(key);
            if (row == null) {
                row = new ForecastRankingRow();
                row.setEntityType(String.valueOf(result.get("entityType")));
                row.setEntityId(((Number) result.get("entityId")).longValue());
                row.setRegionCode(String.valueOf(result.get("regionCode")));
                row.setEntityName(result.get("entityName") == null
                        ? String.valueOf(result.get("regionCode")) : String.valueOf(result.get("entityName")));
                row.setForecastYear(((Number) result.get("forecastYear")).intValue());
                row.setForecastValue(((Number) result.get("value")).doubleValue());
                row.setLowerBound(((Number) result.get("lowerBound")).doubleValue());
                row.setUpperBound(((Number) result.get("upperBound")).doubleValue());
                Object flag = result.get("insufficientFlag");
                row.setInsufficientFlag(flag instanceof Boolean
                        ? ((Boolean) flag).booleanValue()
                        : flag instanceof Number && ((Number) flag).intValue() != 0);
                row.setMethodNote(String.valueOf(result.get("methodNote")));
                byEntity.put(key, row);
            }
        }
        for (ForecastRankingRow row : byEntity.values()) {
            List<Map<String, Object>> series = forecastMapper.findSeriesForEntity(snapshotId,
                    row.getEntityType(), row.getEntityId(), row.getRegionCode());
            if (series.isEmpty()) {
                continue;
            }
            double[] seriesValues = values(series);
            row.setObservedPeriods(seriesValues.length);
            row.setLastPeriod(String.valueOf(series.get(series.size() - 1).get("period")));
            row.setLastValue(round(seriesValues[seriesValues.length - 1]));
            double annualized = trailingAnnualized(seriesValues, row.getEntityType());
            row.setLastAnnualized(round(annualized));
            row.setGrowthRate(round(annualized == 0 ? 0.0
                    : (row.getForecastValue() - annualized) / annualized));
        }
        List<ForecastRankingRow> ranking = new ArrayList<ForecastRankingRow>(byEntity.values());
        Collections.sort(ranking, new Comparator<ForecastRankingRow>() {
            @Override
            public int compare(ForecastRankingRow left, ForecastRankingRow right) {
                return Double.compare(right.getForecastValue(), left.getForecastValue());
            }
        });
        for (int i = 0; i < ranking.size(); i++) {
            ranking.get(i).setRank(i + 1);
        }
        return ranking;
    }

    private double trailingAnnualized(double[] values, String entityType) {
        int count = Math.min(12, values.length);
        double sum = 0.0;
        for (int i = values.length - count; i < values.length; i++) {
            sum += values[i];
        }
        if (count == 0) {
            return 0.0;
        }
        if ("REGION".equals(entityType)) {
            return count == 12 ? sum : sum / count * 12.0;
        }
        // 岗位/技能的可观测月份不等于连续月份，求和会高估年度需求，按均值年化。
        return sum / count * 12.0;
    }

    private String methodNote(ForecastTrainer.Result trained, String entityType, int sample, boolean insufficient) {
        ForecastTrainer.Metrics metrics = trained.getMetrics();
        StringBuilder sb = new StringBuilder();
        sb.append("模型 ").append(trained.getModelLabel()).append("（").append(trained.getModelCode()).append("）");
        if (metrics.hasMetrics()) {
            sb.append("；回测 MAPE ").append(String.format("%.2f", Double.valueOf(metrics.getMape() * 100)))
                    .append("%、MAE ").append(String.format("%.2f", Double.valueOf(metrics.getMae())))
                    .append("（留出 ").append(metrics.getHoldout()).append(" 期）");
        } else {
            sb.append("；样本不足以回测");
        }
        sb.append("；可观测 ").append(sample).append(" 期");
        if (insufficient) {
            sb.append("（<").append(LOCAL_MIN_SAMPLE).append(" 期，仅供参考）");
        }
        if ("REGION".equals(entityType)) {
            sb.append("；年度值 = 未来 12 个月需求合计");
        } else {
            sb.append("；岗位/技能热度为逐月 Top 榜，年度值 = 未来 12 个月热度合计");
        }
        return sb.toString();
    }

    private ForecastEvaluationView evaluationOf(ForecastTrainer.Result trained, int entities) {
        ForecastTrainer.Metrics metrics = trained.getMetrics();
        ForecastEvaluationView view = new ForecastEvaluationView();
        view.setModelCode(trained.getModelCode());
        view.setModelLabel(trained.getModelLabel());
        view.setEvalMethod("ROLLING_HOLDOUT");
        view.setMape(metrics.hasMetrics() ? round(metrics.getMape()) : 0.0);
        view.setMae(metrics.hasMetrics() ? round(metrics.getMae()) : 0.0);
        view.setRmse(metrics.hasMetrics() ? round(metrics.getRmse()) : 0.0);
        view.setHoldout(metrics.getHoldout());
        view.setEntities(entities);
        view.setNote(metrics.hasMetrics()
                ? "留出最后 " + metrics.getHoldout() + " 期回测；MAPE 越低越稳"
                : "样本不足以回测，仅有拟合趋势");
        return view;
    }

    private ForecastEvaluationView aggregateEvaluation(List<ForecastTrainer.Result> trained, int entities,
                                                       String requestedCode) {
        double absErrorSum = 0.0;
        double actualSum = 0.0;
        double maeWeighted = 0.0;
        double sqWeighted = 0.0;
        int count = 0;
        int holdout = 0;
        for (ForecastTrainer.Result result : trained) {
            if (!result.getMetrics().hasMetrics()) {
                continue;
            }
            absErrorSum += result.getMetrics().getAbsErrorSum();
            actualSum += result.getMetrics().getActualSum();
            maeWeighted += result.getMetrics().getMae() * result.getMetrics().getHoldout();
            double rmse = result.getMetrics().getRmse();
            sqWeighted += rmse * rmse * result.getMetrics().getHoldout();
            holdout += result.getMetrics().getHoldout();
            count++;
        }
        if (count == 0) {
            // 所有对象都低于样本门槛：没有可回测的留出期，宁可不写评估也不给 0 误差。
            return null;
        }
        ForecastEvaluationView view = new ForecastEvaluationView();
        // 评估记录“请求的模型”：AUTO 下各实体可能落到 LINEAR/HOLT，逐实体选择写在 method_note。
        view.setModelCode(requestedCode == null || requestedCode.isEmpty() ? LINEAR : requestedCode);
        view.setModelLabel("批量训练");
        view.setEvalMethod("ROLLING_HOLDOUT");
        // 汇总用全局 WAPE（Σ|误差| / Σ|实际值|）与按留出期数加权的 MAE/RMSE：
        // 招聘量常为个位数，逐对象 MAPE 的算术平均会被小样本放大。
        view.setMape(count == 0 || actualSum <= 1e-9 ? 0.0 : round(absErrorSum / actualSum));
        view.setMae(holdout == 0 ? 0.0 : round(maeWeighted / holdout));
        view.setRmse(holdout == 0 ? 0.0 : round(Math.sqrt(sqWeighted / holdout)));
        view.setHoldout(count == 0 ? 0 : holdout / count);
        view.setEntities(entities);
        view.setNote(count == 0 ? "没有可回测的对象" : "全局 WAPE + 按留出期数加权的 MAE/RMSE");
        return view;
    }

    private void persistEvaluation(Long snapshotId, Long modelId, ForecastEvaluationView evaluation,
                                   Long operatorId) {
        if (evaluation == null) {
            return;
        }
        forecastMapper.insertEval(modelId, snapshotId, evaluation.getEvalMethod(),
                evaluation.getMae(), evaluation.getMape(), evaluation.getRmse(),
                evaluationJson(evaluation), operatorId);
        forecastMapper.updateModelEval(modelId, evaluationJson(evaluation));
    }

    /**
     * 把预测结果翻译成面向决策者的白话建议。规则固定、可复核：
     * 增速 ≥10% 建议小步扩、3%~10% 保持微调、±3% 平稳、-10%~-3% 优化方向、≤-10% 控制规模；
     * 样本不足与 MiMo 云端结果单独提示，避免用户把趋势参考当成确定数值。
     */
    private List<ForecastAdviceView> buildAdvice(Long snapshotId, String entityType, String modelVersion,
                                                 List<ForecastRankingRow> ranking,
                                                 ForecastEvaluationView evaluation) {
        List<ForecastAdviceView> advice = new ArrayList<ForecastAdviceView>();
        int shown = 0;
        for (ForecastRankingRow row : ranking) {
            if (row.isInsufficientFlag() || shown >= 3) {
                continue;
            }
            double growth = row.getGrowthRate();
            int percent = (int) Math.round(growth * 100);
            String title;
            String action;
            String level;
            if (growth >= 0.10) {
                title = "需求向上，可以小步扩容";
                action = "建议在下一年度的招生或培训计划里小幅增加（约 5%–10%），先试一学期，等下一期数据确认后再扩大。";
                level = "good";
            } else if (growth >= 0.03) {
                title = "稳中有升，保持并微调";
                action = "建议维持现有规模，把新增的课时或实训资源投到需求增长更快的方向上。";
                level = "good";
            } else if (growth >= -0.03) {
                title = "总体平稳，先把内容做扎实";
                action = "建议规模不扩不缩，重点更新课程内容与实训项目，不必追着短期波动调整。";
                level = "info";
            } else if (growth >= -0.10) {
                title = "温和回落，先优化方向";
                action = "建议压缩新增计划、优化方向设置，不建议一次性大幅缩编，给调整留出一年缓冲。";
                level = "info";
            } else {
                title = "需求收缩，控制新增规模";
                action = "建议控制新招生规模，把资源转向相邻方向，并提前安排教师转岗或能力补充。";
                level = "warn";
            }
            String forecastText = "按当前数据推算，" + row.getForecastYear() + " 年需求约 "
                    + Math.round(row.getForecastValue()) + "，比近 12 个月"
                    + (percent >= 0 ? "高约 " : "低约 ") + Math.abs(percent) + "%。";
            advice.add(new ForecastAdviceView(level, row.getEntityName() + "：" + title,
                    forecastText + action,
                    "对象 " + row.getEntityName() + "，预测值 " + Math.round(row.getForecastValue())
                            + "，增速 " + percent + "%，样本 " + row.getObservedPeriods() + " 期，快照 #" + snapshotId));
            shown++;
        }
        int insufficient = 0;
        for (ForecastRankingRow row : ranking) {
            if (row.isInsufficientFlag()) {
                insufficient++;
            }
        }
        if (insufficient > 0) {
            advice.add(new ForecastAdviceView("warn", "部分对象的数据还不够",
                    "有 " + insufficient + " 个对象样本不足 30 期，只能看方向、不能当作确定数字。建议先补齐月度数据，决策时也把这些对象的权重调低。",
                    "样本不足对象 " + insufficient + " 个（少于 30 期）"));
        }
        if (evaluation != null && evaluation.getMape() > 0.20) {
            advice.add(new ForecastAdviceView("warn", "预测误差偏大，建议多看一眼",
                    "这组预测的回测误差约 " + Math.round(evaluation.getMape() * 100)
                            + "%，短期波动较难压准。建议把结果当方向参考，重要决策再结合企业访谈或招聘平台数据。",
                    "回测 WAPE " + Math.round(evaluation.getMape() * 100) + "%，超过 20% 提示线"));
        }
        if (modelVersion != null && modelVersion.startsWith(MIMO)) {
            advice.add(new ForecastAdviceView("info", "这是云端模型给的参考",
                    "MiMo 结果没有本地回测、也不会生成预警。建议与 LINEAR / HOLT 的本地结果对照，方向一致后再用于教学调整。",
                    "模型 " + modelVersion + "，未做本地回测"));
        }
        if (advice.isEmpty()) {
            advice.add(new ForecastAdviceView("info", "本期还没有可直接使用的预测",
                    "没有对象达到 12 期门槛。建议先补数据或放宽筛选范围，再发起一次预测。",
                    "快照 #" + snapshotId + " 无可用排行"));
        }
        return advice.size() > 5 ? new ArrayList<ForecastAdviceView>(advice.subList(0, 5)) : advice;
    }

    private ForecastEvaluationView loadEvaluation(Long snapshotId, Map<String, Object> snapshot) {
        Map<String, Object> eval = forecastMapper.findEval(snapshotId);
        // 没有评估行就是没有评估：MiMo 批量与无可回测对象的快照不应显示 0.0% 的假指标。
        if (eval == null) {
            return null;
        }
        ForecastEvaluationView view = new ForecastEvaluationView();
        view.setEvalMethod(String.valueOf(eval.get("evalMethod")));
        view.setMape(eval.get("mape") == null ? 0.0
                : round(((Number) eval.get("mape")).doubleValue()));
        view.setMae(eval.get("mae") == null ? 0.0
                : round(((Number) eval.get("mae")).doubleValue()));
        view.setRmse(eval.get("rmse") == null ? 0.0
                : round(((Number) eval.get("rmse")).doubleValue()));
        view.setNote("取自 forecast_eval 留出回测");
        view.setEntities(1);
        view.setHoldout(0);
        view.setModelCode(snapshot == null || snapshot.get("modelCode") == null ? ""
                : String.valueOf(snapshot.get("modelCode")));
        view.setModelLabel(snapshot == null || snapshot.get("modelName") == null ? ""
                : String.valueOf(snapshot.get("modelName")));
        return view;
    }

    private String evaluationJson(ForecastEvaluationView evaluation) {
        Map<String, Object> json = new LinkedHashMap<String, Object>();
        json.put("evalMethod", evaluation.getEvalMethod());
        json.put("mape", Double.valueOf(evaluation.getMape()));
        json.put("mae", Double.valueOf(evaluation.getMae()));
        json.put("rmse", Double.valueOf(evaluation.getRmse()));
        json.put("holdout", Integer.valueOf(evaluation.getHoldout()));
        json.put("entities", Integer.valueOf(evaluation.getEntities()));
        json.put("updatedAt", LocalDateTime.now().toString());
        try {
            return objectMapper.writeValueAsString(json);
        } catch (Exception ex) {
            throw new IllegalStateException("评估指标序列化失败", ex);
        }
    }

    private List<ForecastResultRow> insertResults(Long snapshotId, String entityType, Long entityId,
                                                  String regionCode, List<TrainPoint> points, String methodNote) {
        List<ForecastResultRow> rows = new ArrayList<ForecastResultRow>();
        for (TrainPoint point : points) {
            ForecastResultRow row = new ForecastResultRow();
            row.setSnapshotId(snapshotId);
            row.setEntityType(entityType);
            row.setEntityId(entityId);
            row.setRegionCode(regionCode);
            row.setForecastYear(point.year);
            row.setValue(Double.valueOf(point.value));
            row.setLowerBound(Double.valueOf(point.lower));
            row.setUpperBound(Double.valueOf(point.upper));
            row.setMethodNote(methodNote);
            row.setInsufficient(point.insufficient);
            forecastMapper.insertResult(row);
            rows.add(row);
        }
        return rows;
    }

    /** 只对排行第一年、且增速越过阈值的对象发预警；每条实体一条，避免跨年重复刷屏。 */
    private int createAlerts(List<ForecastRankingRow> ranking, String modelLabel, double threshold,
                             List<ForecastResultRow> results) {
        if (threshold <= 0) {
            return 0;
        }
        Map<String, Long> firstIds = new LinkedHashMap<String, Long>();
        for (ForecastResultRow result : results) {
            String key = entityKey(result.getEntityType(), result.getEntityId(), result.getRegionCode());
            if (!firstIds.containsKey(key)) {
                firstIds.put(key, result.getId());
            }
        }
        int created = 0;
        for (ForecastRankingRow row : ranking) {
            if (row.isInsufficientFlag()) {
                // 低样本对象的“跌幅”多是数据缺口而非真实需求变化，先不对外预警。
                continue;
            }
            double rate = row.getGrowthRate();
            if (Math.abs(rate) < threshold) {
                continue;
            }
            Long resultId = firstIds.get(entityKey(row.getEntityType(), row.getEntityId(), row.getRegionCode()));
            if (resultId == null) {
                continue;
            }
            String alertType;
            if ("SKILL".equals(row.getEntityType())) {
                alertType = rate >= 0 ? "SKILL_SURGE" : "SKILL_DECLINE";
            } else {
                alertType = rate >= 0 ? "JOB_DEMAND_RISE" : "JOB_DEMAND_FALL";
            }
            String thresholdJson = "{\"rate\":" + threshold + ",\"observedPeriods\":"
                    + row.getObservedPeriods() + ",\"model\":\"" + modelLabel + "\"}";
            String basis = "模型 " + modelLabel + " 基于 " + row.getObservedPeriods()
                    + " 个可观测月份；预测 " + row.getForecastYear() + " 年需求 "
                    + String.format("%.2f", Double.valueOf(row.getForecastValue()))
                    + "，较年化基期 " + String.format("%.2f", Double.valueOf(row.getLastAnnualized()))
                    + " 增速 " + String.format("%.2f", Double.valueOf(rate * 100)) + "%，阈值 "
                    + String.format("%.0f", Double.valueOf(threshold * 100)) + "%；结果 id=" + resultId;
            String alertRegion = "REGION".equals(row.getEntityType())
                    ? row.getEntityName() : (row.getRegionCode() == null ? "" : row.getRegionCode());
            forecastMapper.insertAlert(alertType, row.getEntityType(), row.getEntityId(), alertRegion,
                    rate >= 0 ? "UP" : "DOWN", Math.abs(rate), thresholdJson, basis, resultId);
            created++;
        }
        return created;
    }

    private String entityKey(String entityType, Long entityId, String regionCode) {
        return entityType + "|" + entityId + "|" + (regionCode == null ? "" : regionCode);
    }

    private Map<String, List<Map<String, Object>>> groupSeries(List<Map<String, Object>> series) {
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (Map<String, Object> row : series) {
            String key = entityKey(String.valueOf(row.get("entityType")),
                    ((Number) row.get("entityId")).longValue(), String.valueOf(row.get("regionCode")));
            List<Map<String, Object>> list = grouped.get(key);
            if (list == null) {
                list = new ArrayList<Map<String, Object>>();
                grouped.put(key, list);
            }
            list.add(row);
        }
        return grouped;
    }

    private String entityDisplayName(String entityType, Long entityId, String regionCode) {
        if ("REGION".equals(entityType)) {
            return regionCode;
        }
        return entityType + "#" + entityId;
    }

    private Map<?, ?> parseScope(Object scopeJson) {
        if (scopeJson == null || String.valueOf(scopeJson).trim().isEmpty()) {
            throw new IllegalStateException("预测快照缺少范围信息，无法复算");
        }
        try {
            return objectMapper.readValue(String.valueOf(scopeJson), Map.class);
        } catch (Exception ex) {
            throw new IllegalStateException("预测快照范围解析失败", ex);
        }
    }

    private int lastYear(List<Map<String, Object>> rows) {
        String period = String.valueOf(rows.get(rows.size() - 1).get("period"));
        return Integer.parseInt(period.substring(0, 4));
    }

    private String mergedBatches(String entityType, Long entityId, String regionCode) {
        Set<Long> ids = new LinkedHashSet<Long>();
        for (String json : forecastMapper.querySourceBatchJsons(entityType, entityId, regionCode,
                metricCode(entityType))) {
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

    private String scopeJson(String entityType, Long entityId, String regionCode, String mode,
                             int topN, String modelCode) {
        Map<String, Object> scope = new LinkedHashMap<String, Object>();
        scope.put("entityType", entityType);
        scope.put("entityId", entityId);
        scope.put("regionCode", regionCode);
        scope.put("mode", mode);
        scope.put("topN", Integer.valueOf(topN));
        scope.put("modelCode", modelCode);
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

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** 训练点：年度值、区间与样本不足标记。 */
    private static final class TrainPoint {
        private final int year;
        private final double value;
        private final double lower;
        private final double upper;
        private final boolean insufficient;

        TrainPoint(int year, double value, double lower, double upper, boolean insufficient) {
            this.year = year;
            this.value = value;
            this.lower = lower;
            this.upper = upper;
            this.insufficient = insufficient;
        }
    }

    private static final class EntitySeries {
        private final Long entityId;
        private final String entityName;
        private final String regionCode;
        private final List<Map<String, Object>> history;
        private final double[] values;

        EntitySeries(Long entityId, String entityName, String regionCode,
                     List<Map<String, Object>> history, double[] values) {
            this.entityId = entityId;
            this.entityName = entityName;
            this.regionCode = regionCode;
            this.history = history;
            this.values = values;
        }
    }
}
