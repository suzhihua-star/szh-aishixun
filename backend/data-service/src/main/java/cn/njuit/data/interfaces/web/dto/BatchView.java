package cn.njuit.data.interfaces.web.dto;

import cn.njuit.data.persistence.ImportBatchRecord;

/**
 * 导入批次视图。
 *
 * <p>实现来源：T023。
 */
public final class BatchView {

    private final long batchId;
    private final String batchNo;
    private final long sourceId;
    private final String status;
    private final int totalRows;
    private final int successRows;
    private final int failedRows;

    public BatchView(ImportBatchRecord record) {
        this.batchId = record.getId() == null ? 0L : record.getId().longValue();
        this.batchNo = record.getBatchNo();
        this.sourceId = record.getSourceId() == null ? 0L : record.getSourceId().longValue();
        this.status = record.getStatus();
        this.totalRows = record.getTotalRows();
        this.successRows = record.getSuccessRows();
        this.failedRows = record.getFailedRows();
    }

    public long getBatchId() {
        return batchId;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public long getSourceId() {
        return sourceId;
    }

    public String getStatus() {
        return status;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getSuccessRows() {
        return successRows;
    }

    public int getFailedRows() {
        return failedRows;
    }
}
