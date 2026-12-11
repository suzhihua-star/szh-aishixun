package cn.njuit.ai.interfaces.web;

import cn.njuit.ai.application.forecast.ForecastCandidateView;
import cn.njuit.ai.application.forecast.ForecastModelView;
import cn.njuit.ai.application.forecast.ForecastPublishView;
import cn.njuit.ai.application.forecast.ForecastService;
import cn.njuit.ai.application.forecast.ForecastSnapshotSummary;
import cn.njuit.common.web.ApiResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 预测接口（实现来源：T034）。网关把 /api/v1/forecasts 路由到 ai-service。
 */
@RestController
@RequestMapping("/api/v1/forecasts")
public class ForecastController {

    private final ForecastService forecastService;

    public ForecastController(ForecastService forecastService) {
        this.forecastService = forecastService;
    }

    @PostMapping("/publish")
    public ApiResponse<ForecastPublishView> publish(@RequestBody PublishRequest request) {
        return ApiResponse.ok(forecastService.publish(request.getEntityType(), request.getEntityId(),
                request.getRegionCode(), request.getHorizonYears(), request.getModelCode(),
                request.getModelVersion(), request.getDataCutoff(), request.getOperatorId()));
    }

    /** 批量预测 Top N：维度 + 区域 + 年限，返回排行、评估与预警。 */
    @PostMapping("/batch")
    public ApiResponse<ForecastPublishView> publishBatch(@RequestBody BatchRequest request) {
        return ApiResponse.ok(forecastService.publishBatch(request.getEntityType(), request.getRegionCode(),
                request.getProvince(), request.getCity(), request.getHorizonYears(), request.getModelCode(),
                request.getModelVersion(), request.getTopN(), request.getAlertThreshold(),
                request.getDataCutoff(), request.getOperatorId()));
    }

    /** 候选实体：前端下拉与批量范围；区域可再按省份/城市收窄。 */
    @GetMapping("/candidates")
    public ApiResponse<List<ForecastCandidateView>> candidates(
            @RequestParam("entityType") String entityType,
            @RequestParam(value = "limit", defaultValue = "20") int limit,
            @RequestParam(value = "province", defaultValue = "") String province,
            @RequestParam(value = "city", defaultValue = "") String city) {
        return ApiResponse.ok(forecastService.candidates(entityType, limit,
                emptyToNull(province), emptyToNull(city)));
    }

    /** 单个实体的历史序列：点击排行行后按需加载趋势图。 */
    @GetMapping("/{snapshotId}/series")
    public ApiResponse<List<Map<String, Object>>> series(
            @PathVariable("snapshotId") Long snapshotId,
            @RequestParam("entityType") String entityType,
            @RequestParam(value = "entityId", defaultValue = "0") Long entityId,
            @RequestParam(value = "regionCode", defaultValue = "") String regionCode) {
        return ApiResponse.ok(forecastService.loadSeries(snapshotId, entityType, entityId, regionCode));
    }

    @PostMapping("/{snapshotId}/recalc")
    public ApiResponse<Map<String, Object>> recalc(@PathVariable("snapshotId") Long snapshotId) {
        return ApiResponse.ok(forecastService.recalc(snapshotId, Long.valueOf(0)));
    }

    @GetMapping("/models")
    public ApiResponse<List<ForecastModelView>> models() {
        return ApiResponse.ok(forecastService.models());
    }

    @GetMapping
    public ApiResponse<List<ForecastSnapshotSummary>> snapshots(
            @RequestParam(value = "entityType", defaultValue = "") String entityType,
            @RequestParam(value = "status", defaultValue = "") String status,
            @RequestParam(value = "keyword", defaultValue = "") String keyword,
            @RequestParam(value = "limit", defaultValue = "200") int limit) {
        return ApiResponse.ok(forecastService.snapshots(entityType, status, keyword, limit));
    }

    /** 快照备注名；空串清除。 */
    @PutMapping("/{snapshotId}/label")
    public ApiResponse<ForecastSnapshotSummary> label(@PathVariable("snapshotId") Long snapshotId,
                                                      @RequestBody LabelRequest request) {
        return ApiResponse.ok(forecastService.rename(snapshotId, request.getLabel()));
    }

    /** 逻辑删除快照：结果失效、预警关闭，历史行保留（INV-06）。 */
    @DeleteMapping("/{snapshotId}")
    public ApiResponse<Void> delete(@PathVariable("snapshotId") Long snapshotId,
                                    @RequestParam(value = "operatorId", defaultValue = "0") Long operatorId) {
        forecastService.delete(snapshotId, operatorId);
        return ApiResponse.ok(null);
    }

    @GetMapping("/latest-published")
    public ApiResponse<Long> latestPublished() {
        return ApiResponse.ok(forecastService.latestPublishedId());
    }

    @GetMapping("/{snapshotId}")
    public ApiResponse<ForecastPublishView> get(@PathVariable("snapshotId") Long snapshotId) {
        return ApiResponse.ok(forecastService.load(snapshotId));
    }

    /** 空串来自前端的“全国/不限”，在服务边界统一归一为 null。 */
    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /** 快照备注请求；最大 120 字符，空串表示清除。 */
    public static class LabelRequest {
        private String label;

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }
    }

    /** 发布请求：entityType ∈ {JOB, SKILL, REGION}，horizonYears ∈ {1, 2}；REGION 的 entityId 固定 0。 */
    public static class PublishRequest {
        private String entityType;
        private Long entityId;
        private String regionCode;
        private int horizonYears;
        private String modelCode;
        private String modelVersion;
        private LocalDate dataCutoff;
        private Long operatorId;

        public String getEntityType() {
            return entityType;
        }

        public void setEntityType(String entityType) {
            this.entityType = entityType;
        }

        public Long getEntityId() {
            return entityId;
        }

        public void setEntityId(Long entityId) {
            this.entityId = entityId;
        }

        public String getRegionCode() {
            return regionCode;
        }

        public void setRegionCode(String regionCode) {
            this.regionCode = regionCode;
        }

        public int getHorizonYears() {
            return horizonYears;
        }

        public void setHorizonYears(int horizonYears) {
            this.horizonYears = horizonYears;
        }

        public String getModelCode() {
            return modelCode;
        }

        public void setModelCode(String modelCode) {
            this.modelCode = modelCode;
        }

        public String getModelVersion() {
            return modelVersion;
        }

        public void setModelVersion(String modelVersion) {
            this.modelVersion = modelVersion;
        }

        public LocalDate getDataCutoff() {
            return dataCutoff;
        }

        public void setDataCutoff(LocalDate dataCutoff) {
            this.dataCutoff = dataCutoff;
        }

        public Long getOperatorId() {
            return operatorId;
        }

        public void setOperatorId(Long operatorId) {
            this.operatorId = operatorId;
        }
    }

    /** 批量请求：topN 默认 20（上限 50）；alertThreshold<=0 表示不产生预警；省份/城市只对 REGION 生效。 */
    public static class BatchRequest {
        private String entityType;
        private String regionCode;
        private String province;
        private String city;
        private int horizonYears = 1;
        private String modelCode;
        private String modelVersion;
        private int topN = 20;
        private double alertThreshold = 0.20;
        private LocalDate dataCutoff;
        private Long operatorId;

        public String getEntityType() {
            return entityType;
        }

        public void setEntityType(String entityType) {
            this.entityType = entityType;
        }

        public String getRegionCode() {
            return regionCode;
        }

        public void setRegionCode(String regionCode) {
            this.regionCode = regionCode;
        }

        public int getHorizonYears() {
            return horizonYears;
        }

        public void setHorizonYears(int horizonYears) {
            this.horizonYears = horizonYears;
        }

        public String getModelCode() {
            return modelCode;
        }

        public void setModelCode(String modelCode) {
            this.modelCode = modelCode;
        }

        public String getModelVersion() {
            return modelVersion;
        }

        public void setModelVersion(String modelVersion) {
            this.modelVersion = modelVersion;
        }

        public int getTopN() {
            return topN;
        }

        public void setTopN(int topN) {
            this.topN = topN;
        }

        public double getAlertThreshold() {
            return alertThreshold;
        }

        public void setAlertThreshold(double alertThreshold) {
            this.alertThreshold = alertThreshold;
        }

        public LocalDate getDataCutoff() {
            return dataCutoff;
        }

        public void setDataCutoff(LocalDate dataCutoff) {
            this.dataCutoff = dataCutoff;
        }

        public Long getOperatorId() {
            return operatorId;
        }

        public void setOperatorId(Long operatorId) {
            this.operatorId = operatorId;
        }

        public String getProvince() {
            return province;
        }

        public void setProvince(String province) {
            this.province = province;
        }

        public String getCity() {
            return city;
        }

        public void setCity(String city) {
            this.city = city;
        }
    }
}
