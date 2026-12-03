package cn.njuit.system.application.review;

import cn.njuit.common.web.ErrorCode;

/**
 * 发起人自审被拒绝（INV-10 / AC-25）；映射为 403 + REVIEW_SELF_DENIED。
 */
public class ReviewSelfDeniedException extends RuntimeException {

    public ReviewSelfDeniedException(String message) {
        super(message);
    }

    public ErrorCode errorCode() {
        return ErrorCode.REVIEW_SELF_DENIED;
    }
}
