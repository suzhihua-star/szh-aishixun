package cn.njuit.curriculum.application.curriculum;

import java.util.ArrayList;
import java.util.List;

/**
 * 案例资源视图（含版本与关联知识点，AC-19）。
 *
 * <p>实现来源：T038。
 */
public class CaseView {

    private final Long id;
    private final String resourceCode;
    private final String title;
    private final String resourceType;
    private final Integer versionNo;
    private final String status;
    private final String storagePath;
    private final String fileHash;
    private final Long fileSize;
    private final List<Long> kpIds;

    public CaseView(Long id, String resourceCode, String title, String resourceType, Integer versionNo,
            String status, String storagePath, String fileHash, Long fileSize, List<Long> kpIds) {
        this.id = id;
        this.resourceCode = resourceCode;
        this.title = title;
        this.resourceType = resourceType;
        this.versionNo = versionNo;
        this.status = status;
        this.storagePath = storagePath;
        this.fileHash = fileHash;
        this.fileSize = fileSize;
        this.kpIds = kpIds == null ? new ArrayList<>() : new ArrayList<>(kpIds);
    }

    public Long getId() {
        return id;
    }

    public String getResourceCode() {
        return resourceCode;
    }

    public String getTitle() {
        return title;
    }

    public String getResourceType() {
        return resourceType;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public String getStatus() {
        return status;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public String getFileHash() {
        return fileHash;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public List<Long> getKpIds() {
        return new ArrayList<>(kpIds);
    }
}
