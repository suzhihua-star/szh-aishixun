package cn.njuit.data.interfaces.web.dto;

import java.util.List;

/**
 * 导入提交请求体：来源编码 + 文件信息 + 数据行。
 *
 * <p>实现来源：T023。
 */
public final class ImportRequestDto {

    private String sourceCode;
    private Long sourceId;
    private String fileName;
    private String fileHash;
    private List<ImportRowRequest> rows;

    public String getSourceCode() {
        return sourceCode;
    }

    public void setSourceCode(String sourceCode) {
        this.sourceCode = sourceCode;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFileHash() {
        return fileHash;
    }

    public void setFileHash(String fileHash) {
        this.fileHash = fileHash;
    }

    public List<ImportRowRequest> getRows() {
        return rows;
    }

    public void setRows(List<ImportRowRequest> rows) {
        this.rows = rows;
    }
}
