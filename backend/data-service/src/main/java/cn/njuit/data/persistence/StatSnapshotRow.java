package cn.njuit.data.persistence;

/**
 * 新建快照的入参（供 MyBatis useGeneratedKeys 回填 id）。
 */
public class StatSnapshotRow {

    private Long id;
    private String snapshotNo;
    private String metricCode;
    private String scopeJson;
    private String windowStart;
    private String windowEnd;
    private String caliberNote;
    private Long operatorId;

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

    public String getMetricCode() {
        return metricCode;
    }

    public void setMetricCode(String metricCode) {
        this.metricCode = metricCode;
    }

    public String getScopeJson() {
        return scopeJson;
    }

    public void setScopeJson(String scopeJson) {
        this.scopeJson = scopeJson;
    }

    public String getWindowStart() {
        return windowStart;
    }

    public void setWindowStart(String windowStart) {
        this.windowStart = windowStart;
    }

    public String getWindowEnd() {
        return windowEnd;
    }

    public void setWindowEnd(String windowEnd) {
        this.windowEnd = windowEnd;
    }

    public String getCaliberNote() {
        return caliberNote;
    }

    public void setCaliberNote(String caliberNote) {
        this.caliberNote = caliberNote;
    }

    public Long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }
}
