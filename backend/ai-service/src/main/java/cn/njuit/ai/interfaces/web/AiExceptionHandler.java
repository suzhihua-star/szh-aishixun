package cn.njuit.ai.interfaces.web;

import cn.njuit.ai.application.forecast.AiUnavailableException;
import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.NoSuchElementException;

/**
 * ai-service 业务异常 → 统一响应体。
 *
 * <p>实现来源：T029、T054。
 */
@RestControllerAdvice
public class AiExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(ErrorCode.INVALID_ARGUMENT.httpStatus())
                .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, ex.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NoSuchElementException ex) {
        return ResponseEntity.status(ErrorCode.NOT_FOUND.httpStatus())
                .body(ApiResponse.error(ErrorCode.NOT_FOUND, ex.getMessage()));
    }

    @ExceptionHandler(AiUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> handleAiUnavailable(AiUnavailableException ex) {
        return ResponseEntity.status(ErrorCode.AI_UNAVAILABLE.httpStatus())
                .body(ApiResponse.error(ErrorCode.AI_UNAVAILABLE, ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponse<Void>> handleConflict(IllegalStateException ex) {
        return ResponseEntity.status(ErrorCode.STATE_CONFLICT.httpStatus())
                .body(ApiResponse.error(ErrorCode.STATE_CONFLICT, ex.getMessage()));
    }
}
