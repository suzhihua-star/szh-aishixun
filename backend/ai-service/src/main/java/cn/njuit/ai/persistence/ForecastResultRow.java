package cn.njuit.ai.persistence;

/**
 * forecast_result 插入入参。
 */
public class ForecastResultRow {

    private Long id;
    private Long snapshotId;
    private String entityType;
    private Long entityId;
    private String regionCode;
    private int forecastYear;
    private Double value;
    private Double lowerBound;
    private Double upperBound;
    private String methodNote;
    private boolean insufficient;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSnapshotId() {
        return snapshotId;
    }

    public void setSnapshotId(Long snapshotId) {
        this.snapshotId = snapshotId;
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public void setEntityId(Long entityId) {
        this.entityId = entityId;
    }

    public String getRegionCode() {
        return regionCode;
    }

    public void setRegionCode(String regionCode) {
        this.regionCode = regionCode;
    }

    public int getForecastYear() {
        return forecastYear;
    }

    public void setForecastYear(int forecastYear) {
        this.forecastYear = forecastYear;
    }

    public Double getValue() {
        return value;
    }

    public void setValue(Double value) {
        this.value = value;
    }

    public Double getLowerBound() {
        return lowerBound;
    }

    public void setLowerBound(Double lowerBound) {
        this.lowerBound = lowerBound;
    }

    public Double getUpperBound() {
        return upperBound;
    }

    public void setUpperBound(Double upperBound) {
        this.upperBound = upperBound;
    }

    public String getMethodNote() {
        return methodNote;
    }

    public void setMethodNote(String methodNote) {
        this.methodNote = methodNote;
    }

    public boolean isInsufficient() {
        return insufficient;
    }

    public void setInsufficient(boolean insufficient) {
        this.insufficient = insufficient;
    }
}
