package cn.njuit.system.application.review;

/** 复核通过后触发下游生效（覆盖导入 → data-service）。 */
public interface ReviewApplier {

    void apply(long batchId, long reviewerId, long reviewId);
}
