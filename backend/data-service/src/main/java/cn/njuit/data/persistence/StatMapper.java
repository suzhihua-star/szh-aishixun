package cn.njuit.data.persistence;

import cn.njuit.data.application.analysis.StatSnapshotSummary;
import cn.njuit.data.application.analysis.StatValue;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 统计快照与结果持久化（SQL 见 mapper/StatMapper.xml）。
 */
public interface StatMapper {

    /** 同口径（指标 + 窗口 + 范围 + 口径版本）的 READY 快照。 */
    Long findReadySnapshotId(@Param("metricCode") String metricCode,
                             @Param("windowStart") String windowStart,
                             @Param("windowEnd") String windowEnd,
                             @Param("scopeJson") String scopeJson,
                             @Param("caliberNote") String caliberNote);

    int insertSnapshot(StatSnapshotRow row);

    int markReady(@Param("id") Long id, @Param("batchJson") String batchJson);

    /** 新口径就绪后，把同指标/窗口/范围下其他口径的 READY 快照标记为 SUPERSEDED。 */
    int supersedeOtherCaliber(@Param("metricCode") String metricCode,
                              @Param("windowStart") String windowStart,
                              @Param("windowEnd") String windowEnd,
                              @Param("scopeJson") String scopeJson,
                              @Param("caliberNote") String caliberNote);

    int insertResult(@Param("snapshotId") Long snapshotId,
                     @Param("entityType") String entityType,
                     @Param("entityId") Long entityId,
                     @Param("regionCode") String regionCode,
                     @Param("period") String period,
                     @Param("metricValue") double metricValue,
                     @Param("rankNo") int rankNo);

    Map<String, Object> findSnapshot(@Param("id") Long id);

    /** 快照列表：不含逻辑删除（DELETED）的记录。 */
    List<StatSnapshotSummary> findSnapshotSummaries();

    /** 逻辑删除：保留快照与结果，供审计/历史引用（INV-06）。 */
    int markDeleted(@Param("id") Long id);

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

    /** 招聘需求趋势的默认窗口：只取 ACTIVE 岗位/企业/需求的发布日期范围。 */
    Map<String, Object> findPostingDateRange(@Param("province") String province,
                                             @Param("city") String city);

    /** 技能热度/趋势：技能 × 招聘发布月份 -> 去重岗位数。 */
    List<Map<String, Object>> aggregateSkillMonthly(@Param("province") String province,
                                                    @Param("city") String city,
                                                    @Param("windowStart") String windowStart,
                                                    @Param("windowEnd") String windowEnd);

    /** 岗位热度：岗位 × 招聘发布月份 -> 去重招聘需求数（只统计 ACTIVE 岗位/企业/需求）。 */
    List<Map<String, Object>> aggregateJobMonthly(@Param("province") String province,
                                                   @Param("city") String city,
                                                   @Param("windowStart") String windowStart,
                                                   @Param("windowEnd") String windowEnd);

    /** 招聘需求趋势：发布月份 -> ACTIVE 招聘需求条数（不要求技能已复核）。 */
    List<Map<String, Object>> aggregatePostingMonthly(@Param("province") String province,
                                                      @Param("city") String city,
                                                      @Param("windowStart") String windowStart,
                                                      @Param("windowEnd") String windowEnd);

    /** 招聘需求趋势参与计算的批次集合。 */
    List<Long> findPostingSourceBatchIds(@Param("province") String province,
                                         @Param("city") String city,
                                         @Param("windowStart") String windowStart,
                                         @Param("windowEnd") String windowEnd);

    /** 招聘需求趋势下被隔离/关闭的招聘需求数量（INV-09）。 */
    int countQuarantinedPostings(@Param("province") String province,
                                 @Param("city") String city,
                                 @Param("windowStart") String windowStart,
                                 @Param("windowEnd") String windowEnd);
}
