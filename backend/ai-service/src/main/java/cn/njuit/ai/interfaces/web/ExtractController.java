package cn.njuit.ai.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.ai.application.extract.ExtractRunService;
import cn.njuit.ai.application.extract.ExtractTaskService;
import cn.njuit.ai.application.extract.PendingResultRow;
import cn.njuit.ai.application.extract.ReviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 抽取任务与复核队列的 HTTP 接口（AC-08）。
 *
 * <p>实现来源：T029。任务放在 ai-service 而非 data-service：任务表在 ai_db，
 * 由 ai-service 独占写入，避免跨服务直连数据库。
 */
@RestController
@RequestMapping("/api/v1/extract")
public class ExtractController {

    private final ExtractTaskService extractTaskService;
    private final ReviewService reviewService;
    private final ExtractRunService extractRunService;

    public ExtractController(ExtractTaskService extractTaskService, ReviewService reviewService,
                             ExtractRunService extractRunService) {
        this.extractTaskService = extractTaskService;
        this.reviewService = reviewService;
        this.extractRunService = extractRunService;
    }

    /**
     * 按需跑一次 AI 抽取（页面「AI 抽取」按钮）：选尚无结果的岗位 → 入队 → 后台处理。
     * 立即返回 taskId，前端轮询 {@code GET /extract/tasks/{id}} 拿进度。
     */
    @PostMapping("/run")
    public ApiResponse<java.util.Map<String, Object>> run(
            @RequestParam(value = "limit", defaultValue = "5") int limit,
            @RequestParam(value = "province", required = false) String province,
            @RequestParam(value = "city", required = false) String city,
            @RequestHeader(value = "X-User-Id", defaultValue = "0") long operatorId) {
        return ApiResponse.ok(extractRunService.submit(limit, province, city, operatorId));
    }

    /** 抽取任务进度：processed/requested 按岗位计。 */
    @GetMapping("/tasks/{id}")
    public ApiResponse<java.util.Map<String, Object>> taskStatus(@PathVariable("id") long id) {
        return ApiResponse.ok(extractRunService.status(id));
    }

    /** 入队一次抽取。 */
    @PostMapping("/tasks")
    public ApiResponse<Long> enqueue(@RequestBody EnqueueRequest request,
                                     @RequestHeader(value = "X-User-Id", defaultValue = "0") long operatorId) {
        List<Long> jobIds = request.getJobIds();
        long taskId = extractTaskService.enqueue(jobIds, request.getModelVersion(), operatorId);
        return ApiResponse.ok(Long.valueOf(taskId));
    }

    /** Worker 原子领取一条排队任务；无任务时 data 为 null。 */
    @PostMapping("/tasks/claim")
    public ApiResponse<Long> claim() {
        return ApiResponse.ok(extractTaskService.claimNext());
    }

    /** Worker 写入一条抽取结果（复核状态由 INV-04 自动判定）。 */
    @PostMapping("/results")
    public ApiResponse<Long> record(@RequestBody ResultRequest request,
                                    @RequestHeader(value = "X-User-Id", defaultValue = "0") long operatorId) {
        long resultId = extractTaskService.recordResult(request.getTaskId(), request.getJobId(),
                request.getPostingId(), request.getCandidateText(), request.getSkillId(),
                request.getCandidateType(), request.getConfidence(), request.getFieldRisk(),
                request.getModelVersion(), operatorId);
        return ApiResponse.ok(Long.valueOf(resultId));
    }

    /** 待复核抽取结果列表（复核页，T052）。 */
    @GetMapping("/results")
    public ApiResponse<List<PendingResultRow>> pendingResults(
            @RequestParam(value = "status", required = false, defaultValue = "PENDING") String status,
            @RequestParam(value = "limit", required = false, defaultValue = "50") int limit) {
        return ApiResponse.ok(extractTaskService.listByReviewStatus(status, limit));
    }

    /** 人工复核通过。 */
    @PostMapping("/results/{id}/approve")
    public ApiResponse<Void> approve(@PathVariable("id") long id,
                                     @RequestHeader(value = "X-User-Id", defaultValue = "0") long reviewerId) {
        reviewService.approve(id, reviewerId);
        return ApiResponse.ok();
    }

    /** 人工复核驳回。 */
    @PostMapping("/results/{id}/reject")
    public ApiResponse<Void> reject(@PathVariable("id") long id, @RequestBody RejectRequest request,
                                    @RequestHeader(value = "X-User-Id", defaultValue = "0") long reviewerId) {
        reviewService.reject(id, reviewerId, request.getNote());
        return ApiResponse.ok();
    }

    /** 任务收尾。 */
    @PostMapping("/tasks/{id}/finish")
    public ApiResponse<Void> finish(@PathVariable("id") long id, @RequestBody FinishRequest request) {
        extractTaskService.finish(id, request.getProcessed(), request.getFailed());
        return ApiResponse.ok();
    }

    /** 入队请求体。 */
    public static class EnqueueRequest {
        private List<Long> jobIds;
        private String modelVersion;

        public List<Long> getJobIds() {
            return jobIds;
        }

        public void setJobIds(List<Long> jobIds) {
            this.jobIds = jobIds;
        }

        public String getModelVersion() {
            return modelVersion;
        }

        public void setModelVersion(String modelVersion) {
            this.modelVersion = modelVersion;
        }
    }

    /** 结果写入请求体。 */
    public static class ResultRequest {
        private long taskId;
        private long jobId;
        private Long postingId;
        private String candidateText;
        private Long skillId;
        private String candidateType;
        private Double confidence;
        private String fieldRisk;
        private String modelVersion;

        public long getTaskId() {
            return taskId;
        }

        public void setTaskId(long taskId) {
            this.taskId = taskId;
        }

        public long getJobId() {
            return jobId;
        }

        public void setJobId(long jobId) {
            this.jobId = jobId;
        }

        public Long getPostingId() {
            return postingId;
        }

        public void setPostingId(Long postingId) {
            this.postingId = postingId;
        }

        public String getCandidateText() {
            return candidateText;
        }

        public void setCandidateText(String candidateText) {
            this.candidateText = candidateText;
        }

        public Long getSkillId() {
            return skillId;
        }

        public void setSkillId(Long skillId) {
            this.skillId = skillId;
        }

        public String getCandidateType() {
            return candidateType;
        }

        public void setCandidateType(String candidateType) {
            this.candidateType = candidateType;
        }

        public Double getConfidence() {
            return confidence;
        }

        public void setConfidence(Double confidence) {
            this.confidence = confidence;
        }

        public String getFieldRisk() {
            return fieldRisk;
        }

        public void setFieldRisk(String fieldRisk) {
            this.fieldRisk = fieldRisk;
        }

        public String getModelVersion() {
            return modelVersion;
        }

        public void setModelVersion(String modelVersion) {
            this.modelVersion = modelVersion;
        }
    }

    /** 驳回请求体。 */
    public static class RejectRequest {
        private String note;

        public String getNote() {
            return note;
        }

        public void setNote(String note) {
            this.note = note;
        }
    }

    /** 收尾请求体。 */
    public static class FinishRequest {
        private int processed;
        private int failed;

        public int getProcessed() {
            return processed;
        }

        public void setProcessed(int processed) {
            this.processed = processed;
        }

        public int getFailed() {
            return failed;
        }

        public void setFailed(int failed) {
            this.failed = failed;
        }
    }
}
