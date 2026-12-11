package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.application.ingest.ImportRejectedException;
import cn.njuit.data.application.proposal.ProposalEvidenceException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * data-service 业务异常 → 统一响应体。
 *
 * <p>实现来源：T023。
 */
@RestControllerAdvice
public class DataExceptionHandler {

    @ExceptionHandler(ImportRejectedException.class)
    public ResponseEntity<ApiResponse<Void>> handleImportRejected(ImportRejectedException ex) {
        ErrorCode code = ex.errorCode() == null ? ErrorCode.INTERNAL_ERROR : ex.errorCode();
        return ResponseEntity.status(code.httpStatus()).body(ApiResponse.error(code, ex.getMessage()));
    }

    /** 业务校验失败（技能合并成环、别名重复、参数缺失等）。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(ErrorCode.INVALID_ARGUMENT.httpStatus())
                .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, ex.getMessage()));
    }

    /** 状态机冲突：越级评审、并发评审失败、前置数据缺失。 */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(ErrorCode.STATE_CONFLICT.httpStatus())
                .body(ApiResponse.error(ErrorCode.STATE_CONFLICT, ex.getMessage()));
    }

    /** 年度建议缺少统计快照或已发布预测：映射 3104，前端给出可执行提示。 */
    @ExceptionHandler(ProposalEvidenceException.class)
    public ResponseEntity<ApiResponse<Void>> handleProposalEvidence(ProposalEvidenceException ex) {
        return ResponseEntity.status(ErrorCode.EVIDENCE_INSUFFICIENT.httpStatus())
                .body(ApiResponse.error(ErrorCode.EVIDENCE_INSUFFICIENT, ex.getMessage()));
    }
}
