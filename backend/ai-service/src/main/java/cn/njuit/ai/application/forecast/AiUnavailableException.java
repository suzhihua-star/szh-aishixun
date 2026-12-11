package cn.njuit.ai.application.forecast;

/**
 * 外部 AI 能力不可用（未配置 Key、超时、返回不符合契约）。
 *
 * <p>与“参数错误”区分：HTTP 503 + 4002，便于前端提示“切换本地模型或配置 Key”。
 */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
