package cn.njuit.data.application.analysis;

/**
 * 一条统计结果（对应 stat_result）。
 */
public class StatValue {

    private String entityType;
    private Long entityId;
    private String regionCode;
    private String period;
    private double metricValue;
    private Integer rankNo;

    public StatValue() {
    }

    public StatValue(String entityType, Long entityId, String regionCode, String period,
                     double metricValue, Integer rankNo) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.regionCode = regionCode;
        this.period = period;
        this.metricValue = metricValue;
        this.rankNo = rankNo;
    }

    public String getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public String getRegionCode() {
        return regionCode;
    }

    public String getPeriod() {
        return period;
    }

    public double getMetricValue() {
        return metricValue;
    }

    public Integer getRankNo() {
        return rankNo;
    }
}
