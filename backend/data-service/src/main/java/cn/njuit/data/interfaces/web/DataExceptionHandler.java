package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.application.ingest.ImportRejectedException;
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
}
