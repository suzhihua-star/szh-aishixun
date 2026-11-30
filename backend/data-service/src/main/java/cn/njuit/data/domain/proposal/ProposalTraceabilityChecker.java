package cn.njuit.data.domain.proposal;

import java.util.ArrayList;
import java.util.List;

/**
 * 建议可追溯性检查：每条建议必须有依据，年度批次不少于 4 项（INV-05、spec AC-15/AC-18）。
 *
 * <p>实现来源：T019。
 */
public final class ProposalTraceabilityChecker {

    /** 年度建议最少条数。 */
    public static final int ANNUAL_MIN_PROPOSALS = 4;

    public ProposalCheckResult check(Proposal proposal) {
        List<String> violations = new ArrayList<>();
        if (proposal == null || proposal.evidence().isEmpty()) {
            violations.add("EVIDENCE_MISSING");
        }
        return new ProposalCheckResult(violations);
    }

    public AnnualCheckResult checkAnnualBatch(List<Proposal> proposals) {
        List<String> violations = new ArrayList<>();
        int size = proposals == null ? 0 : proposals.size();
        if (size < ANNUAL_MIN_PROPOSALS) {
            violations.add("ANNUAL_MIN_FOUR");
        }
        if (proposals != null) {
            for (Proposal proposal : proposals) {
                if (!check(proposal).ok()) {
                    violations.add("EVIDENCE_MISSING");
                    break;
                }
            }
        }
        return new AnnualCheckResult(violations);
    }
}
