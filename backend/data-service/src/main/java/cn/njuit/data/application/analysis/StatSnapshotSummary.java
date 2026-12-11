package cn.njuit.data.application.analysis;

/**
 * 快照列表行：用于页面直接选择已生成的快照，不再要求用户手输 ID。
 */
public class StatSnapshotSummary {

    private Long id;
    private String snapshotNo;
    private String metricCode;
    private String status;
    private String windowStart;
    private String windowEnd;
    private String builtAt;
    private String province;
    private String city;
    private int valueCount;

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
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

    public String getBuiltAt() {
        return builtAt;
    }

    public void setBuiltAt(String builtAt) {
        this.builtAt = builtAt;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public int getValueCount() {
        return valueCount;
    }

    public void setValueCount(int valueCount) {
        this.valueCount = valueCount;
    }
}
