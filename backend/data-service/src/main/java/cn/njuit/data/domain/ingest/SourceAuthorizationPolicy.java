package cn.njuit.data.domain.ingest;

import java.time.LocalDate;

/**
 * 来源准入策略：未登记、非活跃、授权过期三类来源整批拒绝（INV-07）。
 *
 * <p>实现来源：T011。
 *
 * <p>data_source 表没有授权到期列，这里按「授权日期 + 365 天」计算有效期；
 * 如未来补到期列，应改为读取该列（已在 db-design 的偏差清单登记）。
 */
public final class SourceAuthorizationPolicy {

    /** 授权默认有效天数。 */
    private static final long VALID_DAYS = 365L;

    public AuthorizationDecision evaluate(DataSource source, LocalDate today) {
        if (source == null) {
            return AuthorizationDecision.deny(AuthorizationDenial.NOT_AUTHORIZED);
        }
        if (!source.authorized()) {
            return AuthorizationDecision.deny(AuthorizationDenial.NOT_AUTHORIZED);
        }
        if (source.status() != SourceStatus.ACTIVE) {
            return AuthorizationDecision.deny(AuthorizationDenial.INACTIVE);
        }
        LocalDate granted = source.authorizationDate();
        if (granted == null || granted.plusDays(VALID_DAYS).isBefore(today)) {
            return AuthorizationDecision.deny(AuthorizationDenial.EXPIRED);
        }
        return AuthorizationDecision.allow();
    }
}
