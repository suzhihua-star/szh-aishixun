package cn.njuit.data.application.ingest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 导入结论文本化输出。
 *
 * <p>实现来源：T022。
 */
public final class ImportOutcome {

    private final long batchId;
    private final String batchNo;
    private final String status;
    private final int successRows;
    private final int failedRows;
    private final List<String> errors;

    public ImportOutcome(long batchId, String batchNo, String status, int successRows, int failedRows,
                         List<String> errors) {
        this.batchId = batchId;
        this.batchNo = batchNo;
        this.status = status;
        this.successRows = successRows;
        this.failedRows = failedRows;
        this.errors = errors == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(errors));
    }

    public long batchId() {
        return batchId;
    }

    public String batchNo() {
        return batchNo;
    }

    public String status() {
        return status;
    }

    public int successRows() {
        return successRows;
    }

    public int failedRows() {
        return failedRows;
    }

    public List<String> errors() {
        return errors;
    }

    // Jackson 序列化需要 JavaBean getter；保留上面的访问器供内部调用。
    public long getBatchId() {
        return batchId;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public String getStatus() {
        return status;
    }

    public int getSuccessRows() {
        return successRows;
    }

    public int getFailedRows() {
        return failedRows;
    }

    public List<String> getErrors() {
        return errors;
    }
}
