package cn.njuit.curriculum.application.curriculum;

import cn.njuit.curriculum.persistence.CaseMapper;
import cn.njuit.curriculum.persistence.CaseRow;
import cn.njuit.curriculum.storage.LocalFileStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 案例资源上传、关联与检索（AC-19、REQ-12）。
 *
 * <p>实现来源：T038。
 */
@Service
public class CaseResourceService {

    static final long MAX_FILE_BYTES = 5L * 1024 * 1024;

    private final CaseMapper caseMapper;
    private final LocalFileStore fileStore;

    public CaseResourceService(CaseMapper caseMapper, LocalFileStore fileStore) {
        this.caseMapper = caseMapper;
        this.fileStore = fileStore;
    }

    @Transactional
    public CaseView upload(CaseUpload upload) {
        if (upload == null || upload.getContent() == null || upload.getContent().length == 0) {
            throw new IllegalArgumentException("上传内容不能为空");
        }
        if (upload.getContent().length > MAX_FILE_BYTES) {
            throw new FileTooLargeException("文件大小 " + upload.getContent().length + " 超出上限 " + MAX_FILE_BYTES);
        }
        if (upload.getResourceCode() == null || upload.getResourceCode().trim().isEmpty()) {
            throw new IllegalArgumentException("资源编码不能为空");
        }

        String hash = sha256(upload.getContent());
        CaseRow existing = caseMapper.findByCode(upload.getResourceCode());
        if (existing != null) {
            if (hash.equals(existing.getFileHash())) {
                linkKps(existing.getId(), upload.getKpIds());
                return toView(existing);
            }
            java.nio.file.Path path = fileStore.save(hash, extensionOf(upload.getOriginalFilename()),
                    upload.getContent());
            caseMapper.updateVersion(existing.getId(), path.toString(), hash, (long) upload.getContent().length,
                    mimeOf(upload.getOriginalFilename()));
            linkKps(existing.getId(), upload.getKpIds());
            return toView(caseMapper.findById(existing.getId()));
        }

        java.nio.file.Path path = fileStore.save(hash, extensionOf(upload.getOriginalFilename()),
                upload.getContent());
        CaseRow row = new CaseRow();
        row.setResourceCode(upload.getResourceCode());
        row.setTitle(upload.getTitle() == null ? upload.getResourceCode() : upload.getTitle());
        row.setResourceType(upload.getResourceType() == null ? "CASE" : upload.getResourceType());
        row.setDescription(upload.getDescription());
        row.setStoragePath(path.toString());
        row.setFileHash(hash);
        row.setFileSize((long) upload.getContent().length);
        row.setMimeType(mimeOf(upload.getOriginalFilename()));
        row.setUploaderId(upload.getUploaderId());
        caseMapper.insert(row);
        linkKps(row.getId(), upload.getKpIds());
        return toView(caseMapper.findById(row.getId()));
    }

    @Transactional
    public CaseView link(Long resourceId, List<Long> kpIds) {
        CaseRow row = caseMapper.findById(resourceId);
        if (row == null) {
            throw new IllegalArgumentException("案例资源不存在：" + resourceId);
        }
        linkKps(resourceId, kpIds);
        return toView(caseMapper.findById(resourceId));
    }

    public List<CaseView> search(Long kpId, Long courseId) {
        List<CaseRow> rows;
        if (kpId != null) {
            rows = caseMapper.findByKp(kpId);
        } else if (courseId != null) {
            rows = caseMapper.findByCourse(courseId);
        } else {
            // 案例资源页首屏：未选知识点/课程时浏览全部（上限 200，避免一次拉空全表）。
            rows = caseMapper.findAll(200);
        }
        List<CaseView> views = new ArrayList<>();
        for (CaseRow row : rows) {
            views.add(toView(row));
        }
        return views;
    }

    public CaseView detail(Long id) {
        CaseRow row = caseMapper.findById(id);
        if (row == null) {
            throw new IllegalArgumentException("案例资源不存在：" + id);
        }
        return toView(row);
    }

    private void linkKps(Long resourceId, List<Long> kpIds) {
        if (kpIds == null) {
            return;
        }
        for (Long kpId : kpIds) {
            if (kpId != null) {
                caseMapper.insertKpIgnore(resourceId, kpId);
            }
        }
    }

    private CaseView toView(CaseRow row) {
        return new CaseView(row.getId(), row.getResourceCode(), row.getTitle(), row.getResourceType(),
                row.getVersionNo(), row.getStatus(), row.getStoragePath(), row.getFileHash(),
                row.getFileSize(), caseMapper.findKpIds(row.getId()));
    }

    private String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 || dot == filename.length() - 1 ? "" : filename.substring(dot + 1);
    }

    private String mimeOf(String filename) {
        String ext = extensionOf(filename).toLowerCase(Locale.ROOT);
        if (ext.equals("txt") || ext.equals("md")) {
            return "text/plain";
        }
        if (ext.equals("pdf")) {
            return "application/pdf";
        }
        if (ext.equals("zip")) {
            return "application/zip";
        }
        return "application/octet-stream";
    }

    private String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(content);
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
