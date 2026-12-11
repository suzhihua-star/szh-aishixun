package cn.njuit.ai.persistence;

/**
 * forecast_snapshot 插入入参（回填自增 id）。
 */
public class ForecastSnapshotRow {

    private Long id;
    private String snapshotNo;
    private Long modelId;
    private String scopeJson;
    private int horizonYears;
    private String dataCutoffDate;
    private String sourceBatchIdsJson;
    private int rowCount;
    private String snapshotHash;
    private String minSampleNote;
    private String analysisNote;
    private Long createdBy;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSnapshotNo() {
        return snapshotNo;
    }

    public void setSnapshotNo(String snapshotNo) {
        this.snapshotNo = snapshotNo;
    }

    public Long getModelId() {
        return modelId;
    }

    public void setModelId(Long modelId) {
        this.modelId = modelId;
    }

    public String getScopeJson() {
        return scopeJson;
    }

    public void setScopeJson(String scopeJson) {
        this.scopeJson = scopeJson;
    }

    public int getHorizonYears() {
        return horizonYears;
    }

    public void setHorizonYears(int horizonYears) {
        this.horizonYears = horizonYears;
    }

    public String getDataCutoffDate() {
        return dataCutoffDate;
    }

    public void setDataCutoffDate(String dataCutoffDate) {
        this.dataCutoffDate = dataCutoffDate;
    }

    public String getSourceBatchIdsJson() {
        return sourceBatchIdsJson;
    }

    public void setSourceBatchIdsJson(String sourceBatchIdsJson) {
        this.sourceBatchIdsJson = sourceBatchIdsJson;
    }

    public int getRowCount() {
        return rowCount;
    }

    public void setRowCount(int rowCount) {
        this.rowCount = rowCount;
    }

    public String getSnapshotHash() {
        return snapshotHash;
    }

    public void setSnapshotHash(String snapshotHash) {
        this.snapshotHash = snapshotHash;
    }

    public String getMinSampleNote() {
        return minSampleNote;
    }

    public void setMinSampleNote(String minSampleNote) {
        this.minSampleNote = minSampleNote;
    }

    public String getAnalysisNote() {
        return analysisNote;
    }

    public void setAnalysisNote(String analysisNote) {
        this.analysisNote = analysisNote;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }
}
