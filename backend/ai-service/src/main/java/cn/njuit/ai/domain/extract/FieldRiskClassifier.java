package cn.njuit.ai.domain.extract;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 字段风险分级：默认把未知字段当作关键字段，宁可多一次人工复核。
 *
 * <p>实现来源：T015。
 */
public final class FieldRiskClassifier {

    /** 默认关键字段：岗位、技能、薪资、区域等影响统计口径的字段。 */
    private static final Set<String> KEY_FIELDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "job", "jobTitle", "skill", "salaryMin", "salaryMax", "city", "province",
            "education", "experience", "headcount", "publishDate")));

    public RiskLevel classify(String field) {
        if (field == null) {
            return RiskLevel.KEY;
        }
        return KEY_FIELDS.contains(field) ? RiskLevel.KEY : RiskLevel.LOW;
    }

    public Set<String> keyFields() {
        return KEY_FIELDS;
    }
}
