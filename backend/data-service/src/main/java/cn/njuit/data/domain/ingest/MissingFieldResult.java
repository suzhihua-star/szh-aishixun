package cn.njuit.data.domain.ingest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 字段完整性检查结果。
 *
 * <p>实现来源：T012。
 */
public final class MissingFieldResult {

    private final CompletenessStatus status;
    private final List<MissingField> missingFields;

    public MissingFieldResult(CompletenessStatus status, List<MissingField> missingFields) {
        this.status = status;
        this.missingFields = missingFields == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(missingFields));
    }

    public CompletenessStatus status() {
        return status;
    }

    public List<MissingField> missingFields() {
        return missingFields;
    }

    /** 只有完整记录才可进入统计与预测（INV-09）。 */
    public boolean eligibleForStatistics() {
        return status == CompletenessStatus.COMPLETE;
    }
}
