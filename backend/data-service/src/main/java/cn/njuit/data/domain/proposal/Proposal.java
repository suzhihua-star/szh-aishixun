package cn.njuit.data.domain.proposal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 专业调整建议：必须携带依据链才可发布。
 *
 * <p>实现来源：T018。
 */
public final class Proposal {

    private final long id;
    private final String title;
    private final List<EvidenceRef> evidence;

    public Proposal(long id, String title, List<EvidenceRef> evidence) {
        this.id = id;
        this.title = title;
        this.evidence = evidence == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(evidence));
    }

    public long id() {
        return id;
    }

    public String title() {
        return title;
    }

    public List<EvidenceRef> evidence() {
        return evidence;
    }
}
