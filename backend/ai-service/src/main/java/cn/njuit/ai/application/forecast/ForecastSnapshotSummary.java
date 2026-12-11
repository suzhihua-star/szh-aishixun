package cn.njuit.ai.application.forecast;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 预测快照列表项：让用户按可读的 ID/编号选择快照，而不是手输数字。
 */
public class ForecastSnapshotSummary {

    private Long snapshotId;
    private String snapshotNo;
    private String entityType;
    private String regionCode;
    private String label;
    private String modelCode;
    private String modelName;
    private String modelVersion;
    private Integer horizonYears;
    private String status;
    private LocalDate dataCutoff;
    private LocalDateTime createdAt;
    private Long createdBy;
    private Integer rowCount;
    private Integer alertCount;
    private Double evaluationMape;
    private LocalDateTime deletedAt;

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

    public String getModelCode() {
        return modelCode;
    }

    public void setModelCode(String modelCode) {
        this.modelCode = modelCode;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public Integer getHorizonYears() {
        return horizonYears;
    }

    public void setHorizonYears(Integer horizonYears) {
        this.horizonYears = horizonYears;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDate getDataCutoff() {
        return dataCutoff;
    }

    public void setDataCutoff(LocalDate dataCutoff) {
        this.dataCutoff = dataCutoff;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Integer getRowCount() {
        return rowCount;
    }

    public void setRowCount(Integer rowCount) {
        this.rowCount = rowCount;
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

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public Integer getAlertCount() {
        return alertCount;
    }

    public void setAlertCount(Integer alertCount) {
        this.alertCount = alertCount;
    }

    public Double getEvaluationMape() {
        return evaluationMape;
    }

    public void setEvaluationMape(Double evaluationMape) {
        this.evaluationMape = evaluationMape;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }
}
