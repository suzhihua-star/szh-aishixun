package cn.njuit.data.application.dataset;

/** 数据集导入结果（T076）。 */
public final class DatasetImportResult {

    private final long batchId;
    private final String batchNo;
    private final String fileName;
    private final int rowsRead;
    private final String status;

    public DatasetImportResult(long batchId, String batchNo, String fileName, int rowsRead,
                               String status) {
        this.batchId = batchId;
        this.batchNo = batchNo;
        this.fileName = fileName;
        this.rowsRead = rowsRead;
        this.status = status;
    }

    public long getBatchId() {
        return batchId;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public String getFileName() {
        return fileName;
    }

    public int getRowsRead() {
        return rowsRead;
    }

    public String getStatus() {
        return status;
    }
}
