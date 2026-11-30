package cn.njuit.data.domain.proposal;

/**
 * 一条依据引用：类型 + 对象 id。
 *
 * <p>实现来源：T018。
 */
public final class EvidenceRef {

    private final EvidenceType type;
    private final long refId;

    public EvidenceRef(EvidenceType type, long refId) {
        if (type == null) {
            throw new IllegalArgumentException("依据类型不能为空");
        }
        this.type = type;
        this.refId = refId;
    }

    public EvidenceType type() {
        return type;
    }

    public long refId() {
        return refId;
    }
}
