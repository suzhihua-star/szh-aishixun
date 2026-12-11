package cn.njuit.ai.application.forecast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 发布结果视图（绑定模型版本与输入快照）。
 */
public class ForecastPublishView {

    private Long snapshotId;
    private String snapshotNo;
    private String status;
    private String modelVersion;
    private String modelName;
    private String analysis;
    private int rowCount;
    private int horizonYears;
    private String entityType;
    private String regionCode;
    private String dataCutoff;
    private List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
    /** 选中实体的历史序列（period/metricValue），供趋势图与预测点衔接。 */
    private List<Map<String, Object>> history = new ArrayList<Map<String, Object>>();
    private List<ForecastRankingRow> ranking = new ArrayList<ForecastRankingRow>();
    private ForecastEvaluationView evaluation;

    /** 面向决策者的白话建议：由预测值/增速/样本量按固定规则生成。 */
    private List<ForecastAdviceView> advice = new ArrayList<ForecastAdviceView>();

    public Long getSnapshotId() {
        return snapshotId;
    }

    public void setSnapshotId(Long snapshotId) {
        this.snapshotId = snapshotId;
    }

    public String getSnapshotNo() {
        return snapshotNo;
    }

    public void setSnapshotNo(String snapshotNo) {
        this.snapshotNo = snapshotNo;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getAnalysis() {
        return analysis;
    }

    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    public int getRowCount() {
        return rowCount;
    }

    public void setRowCount(int rowCount) {
        this.rowCount = rowCount;
    }

    public int getHorizonYears() {
        return horizonYears;
    }

    public void setHorizonYears(int horizonYears) {
        this.horizonYears = horizonYears;
    }

    public List<Map<String, Object>> getResults() {
        return results;
    }

    public void setResults(List<Map<String, Object>> results) {
        this.results = results;
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }

    public String getRegionCode() {
        return regionCode;
    }

    public void setRegionCode(String regionCode) {
        this.regionCode = regionCode;
    }

    public String getDataCutoff() {
        return dataCutoff;
    }

    public void setDataCutoff(String dataCutoff) {
        this.dataCutoff = dataCutoff;
    }

    public List<Map<String, Object>> getHistory() {
        return history;
    }

    public void setHistory(List<Map<String, Object>> history) {
        this.history = history;
    }

    public List<ForecastRankingRow> getRanking() {
        return ranking;
    }

    public void setRanking(List<ForecastRankingRow> ranking) {
        this.ranking = ranking;
    }

    public ForecastEvaluationView getEvaluation() {
        return evaluation;
    }

    public void setEvaluation(ForecastEvaluationView evaluation) {
        this.evaluation = evaluation;
    }

    public List<ForecastAdviceView> getAdvice() {
        return advice;
    }

    public void setAdvice(List<ForecastAdviceView> advice) {
        this.advice = advice;
    }
}
