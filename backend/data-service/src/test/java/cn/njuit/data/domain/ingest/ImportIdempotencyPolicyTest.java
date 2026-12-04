package cn.njuit.data.domain.ingest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 导入幂等策略（AC-23 / INV-08）。
 *
 * <p>幂等键 = 来源 + 文件 SHA-256：同源同文件复用既有批次；
 * 指纹不同视为新文件；跨来源即使指纹相同也各自独立。
 *
 * <p>实现来源：T067。
 */
class ImportIdempotencyPolicyTest {

    private final ImportIdempotencyPolicy policy = new ImportIdempotencyPolicy();

    @Test
    void sameSourceAndHashReusesExistingBatch() {
        ImportIdempotencyPolicy.Decision decision =
                policy.decide(Long.valueOf(42L), "ZL2024", "abc123");

        assertEquals(ImportIdempotencyPolicy.Decision.REUSE, decision,
                "AC-23：同一来源同一文件应复用既有批次");
    }

    @Test
    void differentHashCreatesNewBatch() {
        ImportIdempotencyPolicy.Decision decision =
                policy.decide(null, "ZL2024", "def456");

        assertEquals(ImportIdempotencyPolicy.Decision.CREATE, decision,
                "指纹不同应创建新批次");
    }

    @Test
    void sameHashFromAnotherSourceIsNotExclusive() {
        // 查询按「来源 + 指纹」进行，另一个来源没有该指纹的批次 → 仍应新建
        ImportIdempotencyPolicy.Decision decision =
                policy.decide(null, "GOV_STAT", "abc123");

        assertEquals(ImportIdempotencyPolicy.Decision.CREATE, decision,
                "跨来源同文件不得互相拦截");
    }
}
