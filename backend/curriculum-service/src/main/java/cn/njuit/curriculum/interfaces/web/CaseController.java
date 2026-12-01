package cn.njuit.curriculum.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.curriculum.application.curriculum.CaseResourceService;
import cn.njuit.curriculum.application.curriculum.CaseUpload;
import cn.njuit.curriculum.application.curriculum.CaseView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 案例资源接口（AC-19）。
 *
 * <p>实现来源：T038。
 */
@RestController
@RequestMapping("/api/v1/cases")
public class CaseController {

    private final CaseResourceService caseService;

    public CaseController(CaseResourceService caseService) {
        this.caseService = caseService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CaseView> upload(@RequestPart("file") MultipartFile file,
            @RequestParam("resourceCode") String resourceCode,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "resourceType", required = false) String resourceType,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "kpIds", required = false) List<Long> kpIds,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) throws IOException {
        CaseUpload upload = new CaseUpload(resourceCode, title, resourceType, description,
                file.getBytes(), file.getOriginalFilename(),
                kpIds == null ? Collections.emptyList() : kpIds, userId);
        return ApiResponse.ok(caseService.upload(upload));
    }

    @PostMapping("/{id}/kps")
    public ApiResponse<CaseView> link(@PathVariable Long id, @RequestBody KpLinkRequest request) {
        return ApiResponse.ok(caseService.link(id, request.getKpIds()));
    }

    @GetMapping
    public ApiResponse<List<CaseView>> search(@RequestParam(value = "kpId", required = false) Long kpId,
            @RequestParam(value = "courseId", required = false) Long courseId) {
        return ApiResponse.ok(caseService.search(kpId, courseId));
    }

    @GetMapping("/{id}")
    public ApiResponse<CaseView> detail(@PathVariable Long id) {
        return ApiResponse.ok(caseService.detail(id));
    }

    /** 关联知识点请求体。 */
    public static class KpLinkRequest {

        private List<Long> kpIds = new ArrayList<>();

        public List<Long> getKpIds() {
            return kpIds;
        }

        public void setKpIds(List<Long> kpIds) {
            this.kpIds = kpIds;
        }
    }
}
