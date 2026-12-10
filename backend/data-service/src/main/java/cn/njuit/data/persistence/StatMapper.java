package cn.njuit.data.persistence;

import cn.njuit.data.application.analysis.StatValue;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 统计快照与结果持久化（SQL 见 mapper/StatMapper.xml）。
 */
public interface StatMapper {

    /** 同口径（指标 + 窗口 + 范围）的 READY 快照。 */
    Long findReadySnapshotId(@Param("metricCode") String metricCode,
                             @Param("windowStart") String windowStart,
                             @Param("windowEnd") String windowEnd,
                             @Param("scopeJson") String scopeJson);

    int insertSnapshot(StatSnapshotRow row);

    int markReady(@Param("id") Long id, @Param("batchJson") String batchJson);

    int insertResult(@Param("snapshotId") Long snapshotId,
                     @Param("entityType") String entityType,
                     @Param("entityId") Long entityId,
                     @Param("regionCode") String regionCode,
                     @Param("period") String period,
                     @Param("metricValue") double metricValue,
                     @Param("rankNo") int rankNo);

    Map<String, Object> findSnapshot(@Param("id") Long id);

    List<StatValue> findResults(@Param("snapshotId") Long snapshotId);

    /** 隔离/待补全等被排除的技能要求数量（INV-09）。 */
    int countQuarantined(@Param("province") String province,
                         @Param("city") String city,
                         @Param("windowStart") String windowStart,
                         @Param("windowEnd") String windowEnd);

    /** 参与计算的批次集合（只取 stat_eligible=1）。 */
    List<Long> findSourceBatchIds(@Param("province") String province,
                                  @Param("city") String city,
                                  @Param("windowStart") String windowStart,
                                  @Param("windowEnd") String windowEnd);

    /** 某区域招聘数据的实际发布日期范围（窗口留空时回退用）。 */
    Map<String, Object> findDateRange(@Param("province") String province,
                                      @Param("city") String city);

    /** 技能热度：技能 -> 去重岗位数。 */
    List<Map<String, Object>> aggregateSkillHeat(@Param("province") String province,
                                                 @Param("city") String city,
                                                 @Param("windowStart") String windowStart,
                                                 @Param("windowEnd") String windowEnd);
}
