package cn.njuit.data.application.proposal;

/**
 * 年度建议缺少统计快照或已发布预测结果。
 *
 * <p>用专门异常映射到 3104，而不是落到通用 500；前端可提示“先发布预测”。
 */
public class ProposalEvidenceException extends RuntimeException {

    public ProposalEvidenceException(String message) {
        super(message);
    }
}
