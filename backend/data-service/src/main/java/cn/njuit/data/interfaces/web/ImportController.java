package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.application.ingest.ImportCommand;
import cn.njuit.data.application.ingest.ImportOutcome;
import cn.njuit.data.application.ingest.ImportRow;
import cn.njuit.data.application.ingest.IngestApplicationService;
import cn.njuit.data.application.ingest.OverwriteReviewService;
import cn.njuit.data.application.masterdata.RegionDictionary;
import cn.njuit.data.interfaces.web.dto.BatchView;
import cn.njuit.data.interfaces.web.dto.ImportRequestDto;
import cn.njuit.data.interfaces.web.dto.ImportRowRequest;
import cn.njuit.data.persistence.DataSourceMapper;
import cn.njuit.data.persistence.ImportBatchMapper;
import cn.njuit.data.persistence.ImportBatchRecord;
import cn.njuit.data.persistence.SourceRecord;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 导入接口：提交批次、查询批次（doc/api-contract.md §2）。
 *
 * <p>实现来源：T023。事务边界在 {@link IngestApplicationService}，本类只做协议转换：
 * 支持 {@code sourceId}（契约字段）或 {@code sourceCode}（内部调用）两种定位来源的方式。
 */
@RestController
@RequestMapping("/api/v1/imports")
public class ImportController {

    private final IngestApplicationService ingestApplicationService;
    private final ImportBatchMapper importBatchMapper;
    private final DataSourceMapper dataSourceMapper;
    private final OverwriteReviewService overwriteReviewService;
    private final RegionDictionary regionDictionary;

    public ImportController(IngestApplicationService ingestApplicationService,
                            ImportBatchMapper importBatchMapper,
                            DataSourceMapper dataSourceMapper,
                            OverwriteReviewService overwriteReviewService,
                            RegionDictionary regionDictionary) {
        this.ingestApplicationService = ingestApplicationService;
        this.importBatchMapper = importBatchMapper;
        this.dataSourceMapper = dataSourceMapper;
        this.overwriteReviewService = overwriteReviewService;
        this.regionDictionary = regionDictionary;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ImportOutcome>> submit(
            @RequestBody ImportRequestDto request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        String sourceCode = request.getSourceCode();
        if (isBlank(sourceCode) && request.getSourceId() != null) {
            SourceRecord source = dataSourceMapper.findById(request.getSourceId().longValue());
            sourceCode = source == null ? null : source.getSourceCode();
        }
        if (isBlank(sourceCode)) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, "sourceId 或 sourceCode 至少提供一个"));
        }

        List<ImportRow> rows = new ArrayList<ImportRow>();
        List<ImportRowRequest> incoming = request.getRows() == null
                ? Collections.<ImportRowRequest>emptyList() : request.getRows();
        for (ImportRowRequest row : incoming) {
            ImportRow domain = row.toDomain();
            if (isBlank(domain.province()) && !isBlank(domain.city())) {
                String province = regionDictionary.provinceOf(domain.city());
                if (province != null) {
                    domain = domain.withProvince(province);
                }
            }
            rows.add(domain);
        }
        long operator = userId == null ? 0L : userId.longValue();
        ImportOutcome outcome = ingestApplicationService.importBatch(new ImportCommand(
                sourceCode, request.getFileName(), request.getFileHash(), operator, rows));
        return ResponseEntity.ok(ApiResponse.ok(outcome));
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<ApiResponse<OverwriteReviewService.OverwriteApplyOutcome>> review(
            @PathVariable("id") long id,
            @RequestBody ReviewDecisionRequest body,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        if (body == null || body.approved == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, "approved 不能为空"));
        }
        long reviewer = body.reviewerId != null ? body.reviewerId.longValue()
                : (userId == null ? 0L : userId.longValue());
        OverwriteReviewService.OverwriteApplyOutcome outcome =
                overwriteReviewService.apply(id, body.approved.booleanValue(), reviewer);
        return ResponseEntity.ok(ApiResponse.ok(outcome));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<BatchView>>> list(
            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        List<ImportBatchRecord> records = importBatchMapper.findAll(Math.max(1, Math.min(limit, 200)));
        List<BatchView> views = new ArrayList<BatchView>();
        for (ImportBatchRecord record : records) {
            views.add(new BatchView(record));
        }
        return ResponseEntity.ok(ApiResponse.ok(views));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BatchView>> detail(@PathVariable("id") long id) {
        ImportBatchRecord record = importBatchMapper.findById(id);
        if (record == null) {
            return ResponseEntity.status(404)
                    .body(ApiResponse.error(ErrorCode.NOT_FOUND, "批次不存在：" + id));
        }
        return ResponseEntity.ok(ApiResponse.ok(new BatchView(record)));
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /** 覆盖导入复核裁决：approved + 复核人（也可由 X-User-Id 提供）。 */
    public static class ReviewDecisionRequest {
        public Boolean approved;
        public Long reviewerId;
        public Long reviewId;
        public String reason;
    }
}
