package cn.njuit.curriculum.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.curriculum.application.curriculum.DuplicateCourseException;
import cn.njuit.curriculum.application.curriculum.DuplicateKnowledgePointException;
import cn.njuit.curriculum.application.curriculum.FileTooLargeException;
import java.util.NoSuchElementException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * curriculum-service 异常映射（AC-19 超限 413）。
 *
 * <p>实现来源：T038。
 */
@RestControllerAdvice
public class CurriculumExceptionHandler {

    @ExceptionHandler(FileTooLargeException.class)
    public ResponseEntity<ApiResponse<Void>> handleTooLarge(FileTooLargeException ex) {
        return ResponseEntity.status(ex.errorCode().httpStatus())
                .body(ApiResponse.error(ex.errorCode(), ex.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMultipartTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(ErrorCode.FILE_TOO_LARGE.httpStatus())
                .body(ApiResponse.error(ErrorCode.FILE_TOO_LARGE, "文件超出大小限制"));
    }

    @ExceptionHandler(DuplicateCourseException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicateCourse(DuplicateCourseException ex) {
        return ResponseEntity.status(ErrorCode.DUPLICATE.httpStatus())
                .body(ApiResponse.error(ErrorCode.DUPLICATE, ex.getMessage()));
    }

    @ExceptionHandler(DuplicateKnowledgePointException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicateKnowledgePoint(
            DuplicateKnowledgePointException ex) {
        return ResponseEntity.status(ErrorCode.DUPLICATE.httpStatus())
                .body(ApiResponse.error(ErrorCode.DUPLICATE, ex.getMessage()));
    }

    @ExceptionHandler(RoleDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleRoleDenied(RoleDeniedException ex) {
        return ResponseEntity.status(ErrorCode.ROLE_DENIED.httpStatus())
                .body(ApiResponse.error(ErrorCode.ROLE_DENIED, ex.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NoSuchElementException ex) {
        return ResponseEntity.status(ErrorCode.NOT_FOUND.httpStatus())
                .body(ApiResponse.error(ErrorCode.NOT_FOUND, ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(ErrorCode.INVALID_ARGUMENT.httpStatus())
                .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, ex.getMessage()));
    }
}
