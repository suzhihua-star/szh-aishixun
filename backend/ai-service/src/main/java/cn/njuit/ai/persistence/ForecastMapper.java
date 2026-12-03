package cn.njuit.ai.persistence;

import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 预测快照、输入序列、结果与预警（SQL 见 mapper/ForecastMapper.xml）。
 * 实现来源：T034。
 */
public interface ForecastMapper {

    Long findModelId(@Param("modelCode") String modelCode, @Param("version") String version);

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

    List<Map<String, Object>> queryHistory(@Param("entityType") String entityType,
                                           @Param("entityId") Long entityId,
                                           @Param("regionCode") String regionCode);

    List<String> querySourceBatchJsons(@Param("entityType") String entityType,
                                       @Param("entityId") Long entityId,
                                       @Param("regionCode") String regionCode);

    Map<String, Object> findAlertByResult(@Param("forecastResultId") Long forecastResultId);

    List<Map<String, Object>> findAlerts(@Param("status") String status, @Param("limit") int limit);

    Map<String, Object> findAlert(@Param("id") Long id);

    int closeAlert(@Param("id") Long id,
                   @Param("status") String status,
                   @Param("closedBy") Long closedBy,
                   @Param("reason") String reason);

    Map<String, Object> findSnapshot(@Param("id") Long id);
}
