package cn.njuit.system.domain.review;

import cn.njuit.common.web.ErrorCode;

/**
 * 覆盖导入复核单的状态机（INV-10 / AC-25）。
 *
 * <p>状态迁移：PENDING → APPROVED / REJECTED，APPROVED 才允许落库；
 * 发起人不得复核自己提交的请求（plan §4 双人复核）。</p>
 */
public class ReviewRequestPolicy {

    public enum Status {
        PENDING,
        APPROVED,
        REJECTED,
        APPLIED
    }

    public boolean canApply(Status status) {
        return status == Status.APPROVED;
    }

    public ReviewDecision decide(Status current, long requesterId, long reviewerId, boolean approve) {
        if (current != Status.PENDING) {
            return new ReviewDecision(current, false, ErrorCode.STATE_CONFLICT);
        }
        if (reviewerId > 0 && reviewerId == requesterId) {
            return new ReviewDecision(Status.PENDING, false, ErrorCode.REVIEW_SELF_DENIED);
        }
        Status target = approve ? Status.APPROVED : Status.REJECTED;
        return new ReviewDecision(target, approve, null);
    }
}
