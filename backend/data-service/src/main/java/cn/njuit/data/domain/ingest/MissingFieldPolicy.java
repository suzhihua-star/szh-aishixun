package cn.njuit.data.domain.ingest;

import java.util.ArrayList;
import java.util.List;

/**
 * 字段完整性策略：描述过短或缺少技能要求时进入隔离区（INV-09）。
 *
 * <p>实现来源：T013。
 */
public final class MissingFieldPolicy {

    /** 职位描述最少字符数，低于该值无法可靠抽取技能。 */
    public static final int DESCRIPTION_MIN_LENGTH = 20;

    public MissingFieldResult evaluate(PostingDraft draft) {
        List<MissingField> missing = new ArrayList<>();
        String description = draft == null ? null : draft.description();
        if (description == null || description.trim().length() < DESCRIPTION_MIN_LENGTH) {
            missing.add(MissingField.DESCRIPTION_TOO_SHORT);
        }
        if (draft == null || draft.skills() == null || draft.skills().isEmpty()) {
            missing.add(MissingField.SKILL_REQUIREMENT);
        }
        CompletenessStatus status = missing.isEmpty()
                ? CompletenessStatus.COMPLETE : CompletenessStatus.PENDING_COMPLETION;
        return new MissingFieldResult(status, missing);
    }
}
