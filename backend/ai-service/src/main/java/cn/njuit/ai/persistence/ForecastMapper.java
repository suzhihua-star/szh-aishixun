package cn.njuit.ai.persistence;

import cn.njuit.ai.application.forecast.ForecastSnapshotSummary;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 预测快照、输入序列、结果与预警（SQL 见 mapper/ForecastMapper.xml）。
 * 实现来源：T034。
 */
public interface ForecastMapper {

    Long findModelId(@Param("modelCode") String modelCode, @Param("version") String version);

    Map<String, Object> findModel(@Param("modelCode") String modelCode, @Param("version") String version);

    List<Map<String, Object>> findModels();

    /** 快照列表：供下拉选择与管理页筛选；DELETED 也返回，是否展示由调用方决定。 */
    List<ForecastSnapshotSummary> findSnapshotSummaries(@Param("entityType") String entityType,
                                                        @Param("status") String status,
                                                        @Param("keyword") String keyword,
                                                        @Param("limit") int limit);

    /** 人工备注名；空串表示清除。 */
    int renameSnapshot(@Param("snapshotId") Long snapshotId, @Param("label") String label);

    /** 逻辑删除：状态置 DELETED，不物理删除（INV-06）。 */
    int markSnapshotDeleted(@Param("snapshotId") Long snapshotId, @Param("operatorId") Long operatorId);

    int invalidateResults(@Param("snapshotId") Long snapshotId);

    int closeAlertsForSnapshot(@Param("snapshotId") Long snapshotId,
                               @Param("operatorId") Long operatorId,
                               @Param("reason") String reason);

    int updateAnalysis(@Param("snapshotId") Long snapshotId, @Param("analysisNote") String analysisNote);

    int insertSnapshot(@Param("row") ForecastSnapshotRow row);

    int insertSeries(@Param("snapshotId") Long snapshotId,
                     @Param("entityType") String entityType,
                     @Param("entityId") Long entityId,
                     @Param("regionCode") String regionCode,
                     @Param("period") String period,
                     @Param("metricValue") double metricValue,
                     @Param("batchJson") String batchJson);

    int insertResult(@Param("row") ForecastResultRow row);

    int markPublished(@Param("snapshotId") Long snapshotId, @Param("operatorId") Long operatorId);

    int updateRecompute(@Param("resultId") Long resultId,
                        @Param("recomputeValue") double recomputeValue,
                        @Param("recomputeDiff") double recomputeDiff);

    int insertAlert(@Param("alertType") String alertType,
                    @Param("entityType") String entityType,
                    @Param("entityId") Long entityId,
                    @Param("regionCode") String regionCode,
                    @Param("direction") String direction,
                    @Param("magnitude") double magnitude,
                    @Param("thresholdJson") String thresholdJson,
                    @Param("basis") String basis,
                    @Param("forecastResultId") Long forecastResultId);

    List<Map<String, Object>> findResults(@Param("snapshotId") Long snapshotId);

    List<Map<String, Object>> findSeries(@Param("snapshotId") Long snapshotId);

    List<Map<String, Object>> findSeriesForEntity(@Param("snapshotId") Long snapshotId,
                                                  @Param("entityType") String entityType,
                                                  @Param("entityId") Long entityId,
                                                  @Param("regionCode") String regionCode);

    List<Map<String, Object>> queryHistory(@Param("entityType") String entityType,
                                           @Param("entityId") Long entityId,
                                           @Param("regionCode") String regionCode,
                                           @Param("metricCode") String metricCode);

    /** 岗位/技能：同一周期跨城市合计，避免只取一个城市导致排行失真。 */
    List<Map<String, Object>> queryHistoryAcrossRegions(@Param("entityType") String entityType,
                                                        @Param("entityId") Long entityId,
                                                        @Param("metricCode") String metricCode);

    List<String> querySourceBatchJsons(@Param("entityType") String entityType,
                                       @Param("entityId") Long entityId,
                                       @Param("regionCode") String regionCode,
                                       @Param("metricCode") String metricCode);

    /** 岗位/技能/区域候选实体，供排行与下拉选择。 */
    List<Map<String, Object>> findJobCandidates(@Param("limit") int limit,
                                                @Param("minPeriods") int minPeriods);

    List<Map<String, Object>> findSkillCandidates(@Param("limit") int limit,
                                                  @Param("minPeriods") int minPeriods);

    List<Map<String, Object>> findRegionCandidates(@Param("limit") int limit,
                                                   @Param("minPeriods") int minPeriods,
                                                   @Param("province") String province,
                                                   @Param("city") String city);

    int insertEval(@Param("modelId") Long modelId,
                   @Param("snapshotId") Long snapshotId,
                   @Param("evalMethod") String evalMethod,
                   @Param("mae") double mae,
                   @Param("mape") double mape,
                   @Param("rmse") double rmse,
                   @Param("backtestScope") String backtestScope,
                   @Param("evaluatedBy") Long evaluatedBy);

    Map<String, Object> findEval(@Param("snapshotId") Long snapshotId);

    int updateModelEval(@Param("modelId") Long modelId, @Param("evalJson") String evalJson);

    Map<String, Object> findAlertByResult(@Param("forecastResultId") Long forecastResultId);

    List<Map<String, Object>> findAlerts(@Param("status") String status, @Param("limit") int limit);

    Map<String, Object> findAlert(@Param("id") Long id);

    int closeAlert(@Param("id") Long id,
                   @Param("status") String status,
                   @Param("closedBy") Long closedBy,
                   @Param("reason") String reason);

    Map<String, Object> findSnapshot(@Param("id") Long id);

    /** 最新一条已发布预测结果；供其他服务按接口查询，不跨 schema 直接读表。 */
    Long findLatestPublishedId();
}
