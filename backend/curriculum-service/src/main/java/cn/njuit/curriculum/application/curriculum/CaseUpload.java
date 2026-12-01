package cn.njuit.curriculum.application.curriculum;

import java.util.Collections;
import java.util.List;

/**
 * 案例上传命令（AC-19）。
 *
 * <p>实现来源：T038。
 */
public class CaseUpload {

    private final String resourceCode;
    private final String title;
    private final String resourceType;
    private final String description;
    private final byte[] content;
    private final String originalFilename;
    private final List<Long> kpIds;
    private final Long uploaderId;

    public CaseUpload(String resourceCode, String title, String resourceType, String description,
            byte[] content, String originalFilename, List<Long> kpIds, Long uploaderId) {
        this.resourceCode = resourceCode;
        this.title = title;
        this.resourceType = resourceType;
        this.description = description;
        this.content = content;
        this.originalFilename = originalFilename;
        this.kpIds = kpIds == null ? Collections.emptyList() : kpIds;
        this.uploaderId = uploaderId;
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

    public String getDescription() {
        return description;
    }

    public byte[] getContent() {
        return content;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public List<Long> getKpIds() {
        return kpIds;
    }

    public Long getUploaderId() {
        return uploaderId;
    }
}
