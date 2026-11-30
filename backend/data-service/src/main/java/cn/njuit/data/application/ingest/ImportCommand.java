package cn.njuit.data.application.ingest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次导入提交。
 *
 * <p>实现来源：T022。
 */
public final class ImportCommand {

    private final String sourceCode;
    private final String fileName;
    private final String fileHash;
    private final long operatorId;
    private final List<ImportRow> rows;

    public ImportCommand(String sourceCode, String fileName, String fileHash, long operatorId,
                         List<ImportRow> rows) {
        this.sourceCode = sourceCode;
        this.fileName = fileName;
        this.fileHash = fileHash;
        this.operatorId = operatorId;
        this.rows = rows == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(rows));
    }

    public String sourceCode() {
        return sourceCode;
    }

    public String fileName() {
        return fileName;
    }

    public String fileHash() {
        return fileHash;
    }

    public long operatorId() {
        return operatorId;
    }

    public List<ImportRow> rows() {
        return rows;
    }
}
