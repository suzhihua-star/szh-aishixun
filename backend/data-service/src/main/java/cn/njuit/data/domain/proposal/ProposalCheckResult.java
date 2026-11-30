package cn.njuit.data.domain.proposal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 单条建议的可追溯性检查结果。
 *
 * <p>实现来源：T018。
 */
public final class ProposalCheckResult {

    private final List<String> violations;

    public ProposalCheckResult(List<String> violations) {
        this.violations = violations == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(violations));
    }

    public boolean ok() {
        return violations.isEmpty();
    }

    public List<String> violations() {
        return violations;
    }
}
