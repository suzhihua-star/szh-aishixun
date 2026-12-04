package cn.njuit.system.domain.review;

import cn.njuit.common.web.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-25/T071]
 *
 * 覆盖导入复核的四种状态路径（INV-10）：
 * PENDING 不可生效、APPROVED 才可生效、REJECTED 终止、发起人自审被拒。
 */
class ReviewRequestPolicyTest {

    private final ReviewRequestPolicy policy = new ReviewRequestPolicy();

    @Test
    void pendingRequestCannotBeApplied() {
        // 覆盖前原数据不变：PENDING 阶段不允许落库。
        assertFalse(policy.canApply(ReviewRequestPolicy.Status.PENDING));

        ReviewDecision decision = policy.decide(
                ReviewRequestPolicy.Status.PENDING, 1L, 2L, true);
        assertTrue(decision.approved());
        assertEquals(ReviewRequestPolicy.Status.APPROVED, decision.targetStatus());
        assertFalse(policy.canApply(ReviewRequestPolicy.Status.PENDING));
    }

    @Test
    void approvedRequestCanBeApplied() {
        ReviewDecision decision = policy.decide(
                ReviewRequestPolicy.Status.PENDING, 1L, 2L, true);

        assertEquals(ReviewRequestPolicy.Status.APPROVED, decision.targetStatus());
        assertTrue(policy.canApply(decision.targetStatus()));
    }

    @Test
    void rejectedRequestTerminatesAndCannotBeApplied() {
        ReviewDecision decision = policy.decide(
                ReviewRequestPolicy.Status.PENDING, 1L, 2L, false);

        assertFalse(decision.approved());
        assertEquals(ReviewRequestPolicy.Status.REJECTED, decision.targetStatus());
        assertFalse(policy.canApply(decision.targetStatus()));
    }

    @Test
    void requesterCannotReviewOwnRequest() {
        ReviewDecision decision = policy.decide(
                ReviewRequestPolicy.Status.PENDING, 7L, 7L, true);

        assertEquals(ErrorCode.REVIEW_SELF_DENIED, decision.errorCode());
        assertEquals(ReviewRequestPolicy.Status.PENDING, decision.targetStatus());
        assertFalse(policy.canApply(decision.targetStatus()));
    }

    @Test
    void onlyPendingRequestCanBeDecided() {
        ReviewDecision decision = policy.decide(
                ReviewRequestPolicy.Status.APPROVED, 1L, 2L, false);

        assertEquals(ErrorCode.STATE_CONFLICT, decision.errorCode());
        assertEquals(ReviewRequestPolicy.Status.APPROVED, decision.targetStatus());
    }
}
