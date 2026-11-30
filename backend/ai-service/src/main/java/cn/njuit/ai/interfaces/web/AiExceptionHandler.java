package cn.njuit.ai.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * ai-service 业务异常 → 统一响应体。
 *
 * <p>实现来源：T029。
 */
@RestControllerAdvice
public class AiExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(ErrorCode.INVALID_ARGUMENT.httpStatus())
                .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, ex.getMessage()));
    }
}
