package cn.njuit.common.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;

/**
 * 统一异常出口：保证任何错误都返回 {@code {code,message,data,traceId}}。
 *
 * <p>实现来源：T002；错误体形状见 docs/api-contract.md#3。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<ApiResponse<List<String>>> handleBind(BindException ex) {
        List<String> details = new ArrayList<String>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            details.add(fieldError.getField() + ": " + fieldError.getDefaultMessage());
        }
        return respond(ErrorCode.VALIDATION_FAILED, "参数校验失败", details);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<List<String>>> handleConstraint(ConstraintViolationException ex) {
        List<String> details = new ArrayList<String>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            details.add(violation.getPropertyPath() + ": " + violation.getMessage());
        }
        return respond(ErrorCode.VALIDATION_FAILED, "参数校验失败", details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            HttpRequestMethodNotSupportedException.class})
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(Exception ex) {
        return respond(ErrorCode.INVALID_ARGUMENT, ErrorCode.INVALID_ARGUMENT.defaultMessage());
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NoHandlerFoundException ex) {
        return respond(ErrorCode.NOT_FOUND, "路径不存在: " + ex.getRequestURL());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        log.error("未处理异常 traceId={}", TraceId.current(), ex);
        return respond(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.defaultMessage());
    }

    private <T> ResponseEntity<ApiResponse<T>> respond(ErrorCode code, String message) {
        return respond(code, message, null);
    }

    private <T> ResponseEntity<ApiResponse<T>> respond(ErrorCode code, String message, T data) {
        HttpStatus status = HttpStatus.valueOf(code.httpStatus());
        return ResponseEntity.status(status)
                .body(ApiResponse.of(code.code(), message, data, TraceId.current()));
    }
}
