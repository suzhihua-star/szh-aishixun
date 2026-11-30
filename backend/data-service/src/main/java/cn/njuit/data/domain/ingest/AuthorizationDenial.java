package cn.njuit.data.domain.ingest;

/**
 * 来源准入被拒的原因。
 *
 * <p>实现来源：T010。
 */
public enum AuthorizationDenial {
    /** 可以通过。 */
    NONE,
    /** 未完成授权登记。 */
    NOT_AUTHORIZED,
    /** 授权已过有效期。 */
    EXPIRED,
    /** 来源已暂停或停用。 */
    INACTIVE
}
