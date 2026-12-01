package cn.njuit.curriculum.application.curriculum;

import cn.njuit.common.web.ErrorCode;

/**
 * 上传文件超出限制（AC-19，HTTP 413）。
 *
 * <p>实现来源：T038。
 */
public class FileTooLargeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public FileTooLargeException(String message) {
        super(message);
    }

    public ErrorCode errorCode() {
        return ErrorCode.FILE_TOO_LARGE;
    }
}
