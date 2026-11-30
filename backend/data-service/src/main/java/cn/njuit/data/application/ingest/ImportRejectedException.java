package cn.njuit.data.application.ingest;

import cn.njuit.common.web.ErrorCode;

/**
 * 导入被拒绝：整批不落库，携带业务错误码与逐行错误。
 *
 * <p>实现来源：T022。
 */
public class ImportRejectedException extends RuntimeException {

    private final ErrorCode errorCode;

    public ImportRejectedException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
