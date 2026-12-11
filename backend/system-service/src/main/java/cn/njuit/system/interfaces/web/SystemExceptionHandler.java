package cn.njuit.system.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.system.application.audit.AuditUnavailableException;
import cn.njuit.system.application.review.ReviewSelfDeniedException;
import java.util.NoSuchElementException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 系统服务异常映射（AC-20 / AC-22）。
 *
 * <p>实现来源：T044。审计不可用时一律 503，主操作不视为成功。
 */
@RestControllerAdvice
public class SystemExceptionHandler {

    @ExceptionHandler(AuditUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> onAuditUnavailable(AuditUnavailableException ex) {
        ErrorCode code = ex.errorCode();
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, "审计服务不可用，操作已拒绝"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> onInvalidArgument(IllegalArgumentException ex) {
        ErrorCode code = ErrorCode.INVALID_ARGUMENT;
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, ex.getMessage()));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiResponse<Void>> onDuplicate(DuplicateKeyException ex) {
        ErrorCode code = ErrorCode.DUPLICATE;
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, ex.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponse<Void>> onNotFound(NoSuchElementException ex) {
        ErrorCode code = ErrorCode.NOT_FOUND;
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponse<Void>> onStateConflict(IllegalStateException ex) {
        ErrorCode code = ErrorCode.STATE_CONFLICT;
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, ex.getMessage()));
    }

    @ExceptionHandler(ReviewSelfDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> onSelfReviewDenied(ReviewSelfDeniedException ex) {
        ErrorCode code = ex.errorCode();
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> onAccessDenied(AccessDeniedException ex) {
        ErrorCode code = ErrorCode.FORBIDDEN;
        return ResponseEntity.status(code.httpStatus())
                .body(ApiResponse.error(code, ex.getMessage()));
    }
}
