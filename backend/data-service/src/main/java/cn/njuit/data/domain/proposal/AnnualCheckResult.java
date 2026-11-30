package cn.njuit.data.domain.proposal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 年度建议批量发布前的检查结果。
 *
 * <p>实现来源：T018。
 */
public final class AnnualCheckResult {

    private final List<String> violations;

    public AnnualCheckResult(List<String> violations) {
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
