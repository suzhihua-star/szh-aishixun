package cn.njuit.data.domain.ingest;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-03][AC-04][T012]
 */
class DedupAndMissingPolicyTest {

    private final DedupPolicy dedup = new DedupPolicy();
    private final MissingFieldPolicy missing = new MissingFieldPolicy();

    private PostingFingerprint fingerprint(String enterprise, String job, String city, LocalDate date) {
        return new PostingFingerprint(enterprise, job, city, date);
    }

    @Test
    @DisplayName("同源且指纹一致判定为可合并")
    void mergesSameSourceSameFingerprint() {
        PostingFingerprint left = fingerprint("京北方", "Java开发工程师", "南京", LocalDate.of(2024, 6, 1));
        PostingFingerprint right = fingerprint(" 京北方 ", "java开发工程师", "南京", LocalDate.of(2024, 6, 1));

        assertEquals(dedup.dedupeKey(left), dedup.dedupeKey(right));
        assertTrue(dedup.mergeable("ZL", left, "ZL", right));
    }

    @Test
    @DisplayName("跨来源同指纹不合并，只记录疑似重复")
    void doesNotMergeAcrossSources() {
        PostingFingerprint left = fingerprint("京北方", "Java开发工程师", "南京", LocalDate.of(2024, 6, 1));

        assertFalse(dedup.mergeable("ZL", left, "GOV", left));
    }

    @Test
    @DisplayName("关键字段不同则指纹不同")
    void differentFingerprintProducesDifferentKey() {
        PostingFingerprint left = fingerprint("京北方", "Java开发工程师", "南京", LocalDate.of(2024, 6, 1));
        PostingFingerprint right = fingerprint("京北方", "Java开发工程师", "上海", LocalDate.of(2024, 6, 1));

        assertNotEquals(dedup.dedupeKey(left), dedup.dedupeKey(right));
        assertFalse(dedup.mergeable("ZL", left, "ZL", right));
    }

    @Test
    @DisplayName("缺少技能要求标记为待补全并从统计中排除")
    void marksMissingSkillRequirement() {
        PostingDraft draft = PostingDraft.of("Java开发工程师", "南京", LocalDate.of(2024, 6, 1),
                "负责后端服务开发，参与需求分析与接口设计", java.util.Collections.emptyList());

        MissingFieldResult result = missing.evaluate(draft);

        assertEquals(CompletenessStatus.PENDING_COMPLETION, result.status());
        assertTrue(result.missingFields().contains(MissingField.SKILL_REQUIREMENT));
        assertFalse(result.eligibleForStatistics());
    }

    @Test
    @DisplayName("职位描述过短标记为待补全")
    void marksTooShortDescription() {
        PostingDraft draft = PostingDraft.of("Java开发工程师", "南京", LocalDate.of(2024, 6, 1),
                "招Java", java.util.Arrays.asList("Java"));

        MissingFieldResult result = missing.evaluate(draft);

        assertEquals(CompletenessStatus.PENDING_COMPLETION, result.status());
        assertTrue(result.missingFields().contains(MissingField.DESCRIPTION_TOO_SHORT));
        assertFalse(result.eligibleForStatistics());
    }

    @Test
    @DisplayName("字段齐全视为完整，可参与统计")
    void completeDraftIsEligible() {
        PostingDraft draft = PostingDraft.of("Java开发工程师", "南京", LocalDate.of(2024, 6, 1),
                "负责后端服务开发，参与需求分析与接口设计，要求熟悉Spring Boot", java.util.Arrays.asList("Java", "Spring Boot"));

        MissingFieldResult result = missing.evaluate(draft);

        assertEquals(CompletenessStatus.COMPLETE, result.status());
        assertTrue(result.missingFields().isEmpty());
        assertTrue(result.eligibleForStatistics());
    }
}
