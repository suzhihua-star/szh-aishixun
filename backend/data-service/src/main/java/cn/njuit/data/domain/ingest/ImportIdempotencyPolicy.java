package cn.njuit.data.domain.ingest;

/**
 * 导入幂等策略（AC-23 / INV-08）。
 *
 * <p>幂等键由「来源 + 文件 SHA-256」组成：调用方先按该键查既有批次，
 * 命中则复用、未命中则新建。跨来源的相同文件互不影响。
 *
 * <p>实现来源：T068。
 */
public class ImportIdempotencyPolicy {

    /** 本次提交的处理方式。 */
    public enum Decision {
        /** 复用既有批次，不再写业务数据。 */
        REUSE,
        /** 创建新批次并入库。 */
        CREATE
    }

    /**
     * 根据「同来源同指纹」的查询结果决定复用还是新建。
     *
     * @param existingBatchId 同来源同指纹的既有批次 id；没有则为 null
     */
    public Decision decide(Long existingBatchId, String sourceCode, String fileHash) {
        if (sourceCode == null || sourceCode.trim().isEmpty()) {
            throw new IllegalArgumentException("来源不能为空：幂等键必须包含来源维度（AC-23）");
        }
        if (fileHash == null || fileHash.trim().isEmpty()) {
            throw new IllegalArgumentException("文件指纹不能为空：幂等键必须包含 SHA-256（AC-23）");
        }
        return existingBatchId == null ? Decision.CREATE : Decision.REUSE;
    }
}
