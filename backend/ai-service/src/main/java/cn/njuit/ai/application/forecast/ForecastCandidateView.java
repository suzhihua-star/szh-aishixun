package cn.njuit.ai.application.forecast;

/**
 * 预测候选实体：下拉选择与排行入口。
 *
 * <p>observedPeriods 是「可观测月份数」而非自然月跨度——岗位/技能热度是逐月 Top 榜，
 * 岗位不在榜内的月份没有记录，不能当 0 处理，因此这里把可观测样本量显式暴露给用户。
 */
public class ForecastCandidateView {

    private String entityType;
    private Long entityId;
    private String entityName;
    private int observedPeriods;
    private String lastPeriod;
    private double lastValue;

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
}
