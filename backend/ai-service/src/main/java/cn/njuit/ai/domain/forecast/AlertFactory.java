package cn.njuit.ai.domain.forecast;

/**
 * 预警工厂：判断依据为空或没有数据/预测来源时拒绝生成，避免无依据告警。
 *
 * <p>实现来源：T019。
 */
public final class AlertFactory {

    public Alert build(AlertDraft draft) {
        if (draft == null) {
            throw new IllegalArgumentException("预警草稿不能为空");
        }
        if (draft.basis() == null || draft.basis().trim().isEmpty()) {
            throw new IllegalArgumentException("预警必须给出判断依据");
        }
        if (draft.statSnapshotId() == null && draft.forecastResultId() == null) {
            throw new IllegalArgumentException("预警必须关联统计快照或预测结果");
        }
        return new Alert(draft.type(), draft.entityType(), draft.entityId(), draft.regionCode(),
                draft.direction(), draft.magnitude(), draft.thresholdJson(), draft.basis().trim(),
                draft.statSnapshotId(), draft.forecastResultId());
    }
}
