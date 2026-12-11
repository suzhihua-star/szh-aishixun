package cn.njuit.ai.application.forecast;

/**
 * 需求排行行：按预测年度需求值降序，带增速与样本充足度。
 */
public class ForecastRankingRow {

    private int rank;
    private String entityType;
    private Long entityId;
    private String regionCode;
    private String entityName;
    private int observedPeriods;
    private String lastPeriod;
    private double lastValue;
    private double lastAnnualized;
    private int forecastYear;
    private double forecastValue;
    private double lowerBound;
    private double upperBound;
    private double growthRate;
    private boolean insufficientFlag;
    private String methodNote;

    public int getRank() {
        return rank;
    }

    public void setRank(int rank) {
        this.rank = rank;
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

    public String getEntityName() {
        return entityName;
    }

    public void setEntityName(String entityName) {
        this.entityName = entityName;
    }

    public int getObservedPeriods() {
        return observedPeriods;
    }

    public void setObservedPeriods(int observedPeriods) {
        this.observedPeriods = observedPeriods;
    }

    public String getLastPeriod() {
        return lastPeriod;
    }

    public void setLastPeriod(String lastPeriod) {
        this.lastPeriod = lastPeriod;
    }

    public double getLastValue() {
        return lastValue;
    }

    public void setLastValue(double lastValue) {
        this.lastValue = lastValue;
    }

    public double getLastAnnualized() {
        return lastAnnualized;
    }

    public void setLastAnnualized(double lastAnnualized) {
        this.lastAnnualized = lastAnnualized;
    }

    public int getForecastYear() {
        return forecastYear;
    }

    public void setForecastYear(int forecastYear) {
        this.forecastYear = forecastYear;
    }

    public double getForecastValue() {
        return forecastValue;
    }

    public void setForecastValue(double forecastValue) {
        this.forecastValue = forecastValue;
    }

    public double getLowerBound() {
        return lowerBound;
    }

    public void setLowerBound(double lowerBound) {
        this.lowerBound = lowerBound;
    }

    public double getUpperBound() {
        return upperBound;
    }

    public void setUpperBound(double upperBound) {
        this.upperBound = upperBound;
    }

    public double getGrowthRate() {
        return growthRate;
    }

    public void setGrowthRate(double growthRate) {
        this.growthRate = growthRate;
    }

    public boolean isInsufficientFlag() {
        return insufficientFlag;
    }

    public void setInsufficientFlag(boolean insufficientFlag) {
        this.insufficientFlag = insufficientFlag;
    }

    public String getMethodNote() {
        return methodNote;
    }

    public void setMethodNote(String methodNote) {
        this.methodNote = methodNote;
    }
}
