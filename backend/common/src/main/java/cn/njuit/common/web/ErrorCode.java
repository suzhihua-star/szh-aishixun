package cn.njuit.common.web;

/**
 * 业务错误码与 HTTP 状态码映射。
 *
 * <p>段位遵循 plan.md#3：{@code 0} 成功、{@code 1xxx} 参数、{@code 2xxx} 权限、
 * {@code 3xxx} 业务规则、{@code 4xxx} 依赖失败、{@code 5xxx} 系统。
 * 语义名与 docs/api-contract.md §3 对齐。
 *
 * <p>实现来源：T002。
 */
public enum ErrorCode {

    SUCCESS(0, 200, "ok"),
    INVALID_ARGUMENT(1001, 400, "参数格式错误"),
    FILE_TOO_LARGE(1003, 413, "文件超出大小限制"),
    VALIDATION_FAILED(1002, 400, "参数校验失败"),
    UNAUTHENTICATED(2001, 401, "未登录或令牌失效"),
    FORBIDDEN(2002, 403, "无权访问"),
    ROLE_DENIED(2003, 403, "角色权限不足"),
    REVIEW_SELF_DENIED(2004, 403, "发起人不能复核自己的申请"),
    NOT_FOUND(3001, 404, "资源不存在"),
    STATE_CONFLICT(3002, 409, "当前状态不允许该操作"),
    DUPLICATE(3003, 409, "数据重复"),
    SOURCE_NOT_AUTHORIZED(3101, 422, "数据来源未完成授权登记"),
    KEY_FIELD_UNREVIEWED(3102, 422, "关键字段尚未复核"),
    INSUFFICIENT_SAMPLE(3103, 422, "样本不足，无法给出可靠预测"),
    EVIDENCE_INSUFFICIENT(3104, 422, "缺少可追溯的依据链"),
    REVIEW_REQUIRED(3105, 422, "该操作需先通过复核"),
    AUDIT_UNAVAILABLE(4001, 503, "审计服务不可用"),
    AI_UNAVAILABLE(4002, 503, "AI 能力不可用"),
    STORAGE_UNAVAILABLE(4003, 503, "存储服务不可用"),
    INTERNAL_ERROR(5000, 500, "系统内部错误");

    private final int code;
    private final int httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, int httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public int code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String defaultMessage() {
        return defaultMessage;
    }

    public static ErrorCode fromCode(int code) {
        for (ErrorCode value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return INTERNAL_ERROR;
    }
}
