package cn.njuit.ai.domain.extract;

/**
 * 抽取字段的风险分级：关键字段必须人工复核（INV-04）。
 *
 * <p>实现来源：T016。
 */
public enum RiskLevel {
    /** 关键字段，必须人工复核。 */
    KEY,
    /** 低风险字段，达到置信度阈值可自动生效。 */
    LOW
}
