package cn.njuit.system.domain.review;

import cn.njuit.common.web.ErrorCode;

/** 一次复核裁决的结果：目标状态、是否通过、以及被拒绝时的错误码。 */
public final class ReviewDecision {

    private final ReviewRequestPolicy.Status targetStatus;
    private final boolean approved;
    private final ErrorCode errorCode;

    public ReviewDecision(ReviewRequestPolicy.Status targetStatus, boolean approved, ErrorCode errorCode) {
        this.targetStatus = targetStatus;
        this.approved = approved;
        this.errorCode = errorCode;
    }

    public ReviewRequestPolicy.Status targetStatus() {
        return targetStatus;
    }

    public boolean approved() {
        return approved;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
