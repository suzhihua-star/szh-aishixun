package cn.njuit.data.domain.ingest;

import cn.njuit.common.web.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-02][T010]
 *
 * <p>来源授权准入的失败路径优先：未登记、授权过期、来源失效都不允许产生正式数据。
 */
class SourceAuthorizationPolicyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final LocalDate RECENT = TODAY.minusMonths(3);
    private static final LocalDate EXPIRED = TODAY.minusDays(400);

    private final SourceAuthorizationPolicy policy = new SourceAuthorizationPolicy();

    private DataSource source(boolean authorized, LocalDate authorizationDate, SourceStatus status) {
        return new DataSource("ZL", "智联招聘公开信息", SourceType.PLATFORM_PUBLIC,
                authorized, authorizationDate, status, "仅使用岗位层面公开信息");
    }

    @Test
    @DisplayName("已授权且在有效期内的来源放行")
    void allowsAuthorizedActiveSourceWithinValidity() {
        AuthorizationDecision decision = policy.evaluate(source(true, RECENT, SourceStatus.ACTIVE), TODAY);

        assertTrue(decision.allowed());
        assertEquals(AuthorizationDenial.NONE, decision.denial());
        assertNull(decision.errorCode());
    }

    @Test
    @DisplayName("未完成授权登记的来源拒绝")
    void deniesUnauthorizedSource() {
        AuthorizationDecision decision = policy.evaluate(source(false, null, SourceStatus.ACTIVE), TODAY);

        assertFalse(decision.allowed());
        assertEquals(AuthorizationDenial.NOT_AUTHORIZED, decision.denial());
        assertEquals(ErrorCode.SOURCE_NOT_AUTHORIZED, decision.errorCode());
    }

    @Test
    @DisplayName("授权已过有效期的来源拒绝")
    void deniesExpiredAuthorization() {
        AuthorizationDecision decision = policy.evaluate(source(true, EXPIRED, SourceStatus.ACTIVE), TODAY);

        assertFalse(decision.allowed());
        assertEquals(AuthorizationDenial.EXPIRED, decision.denial());
        assertEquals(ErrorCode.SOURCE_NOT_AUTHORIZED, decision.errorCode());
    }

    @Test
    @DisplayName("已失效来源即使授权登记过也拒绝")
    void deniesInactiveSource() {
        AuthorizationDecision decision = policy.evaluate(source(true, RECENT, SourceStatus.SUSPENDED), TODAY);

        assertFalse(decision.allowed());
        assertEquals(AuthorizationDenial.INACTIVE, decision.denial());
        assertEquals(ErrorCode.SOURCE_NOT_AUTHORIZED, decision.errorCode());
    }
}
