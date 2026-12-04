package cn.njuit.data.application.analysis;

import java.util.ArrayList;
import java.util.List;

/**
 * 统计快照视图（对外返回；数值可回溯 sourceBatchIds）。
 */
public class StatSnapshotView {

    private Long id;
    private String snapshotNo;
    private String metricCode;
    private String status;
    private String windowStart;
    private String windowEnd;
    private List<Long> sourceBatchIds = new ArrayList<Long>();
    private int quarantinedCount;
    private List<StatValue> values = new ArrayList<StatValue>();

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

    public List<Long> getSourceBatchIds() {
        return sourceBatchIds;
    }

    public int getQuarantinedCount() {
        return quarantinedCount;
    }

    public void setQuarantinedCount(int quarantinedCount) {
        this.quarantinedCount = quarantinedCount;
    }

    public void setSourceBatchIds(List<Long> sourceBatchIds) {
        this.sourceBatchIds = sourceBatchIds;
    }

    public List<StatValue> getValues() {
        return values;
    }

    public void setValues(List<StatValue> values) {
        this.values = values;
    }
}
