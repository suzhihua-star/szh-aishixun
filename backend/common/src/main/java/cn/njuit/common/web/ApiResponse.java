package cn.njuit.common.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Objects;

/**
 * 统一响应体 {@code {code,message,data,traceId}}。
 *
 * <p>实现来源：T002 / plan.md#3（统一响应体与错误码段位）。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public final class ApiResponse<T> {

    private final int code;
    private final String message;
    private final T data;
    private final String traceId;

    private ApiResponse(int code, String message, T data, String traceId) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.traceId = traceId;
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<T>(ErrorCode.SUCCESS.code(), "ok", data, TraceId.current());
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<Void>(ErrorCode.SUCCESS.code(), "ok", null, TraceId.current());
    }

    /** 显式指定 traceId 的构造入口，供异常处理器在无过滤器上下文时使用。 */
    public static <T> ApiResponse<T> of(int code, String message, T data, String traceId) {
        return new ApiResponse<T>(code, message, data, traceId);
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode, String message) {
        return new ApiResponse<T>(errorCode.code(), message, null, TraceId.current());
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode) {
        return new ApiResponse<T>(errorCode.code(), errorCode.defaultMessage(), null, TraceId.current());
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public String getTraceId() {
        return traceId;
    }

    public boolean isSuccess() {
        return code == ErrorCode.SUCCESS.code();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ApiResponse)) {
            return false;
        }
        ApiResponse<?> that = (ApiResponse<?>) o;
        return code == that.code
                && Objects.equals(message, that.message)
                && Objects.equals(data, that.data)
                && Objects.equals(traceId, that.traceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, message, data, traceId);
    }
}

