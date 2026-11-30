package cn.njuit.ai.interfaces.web;

import cn.njuit.ai.application.forecast.ForecastPublishView;
import cn.njuit.ai.application.forecast.ForecastService;
import cn.njuit.common.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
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

    @PostMapping("/{snapshotId}/recalc")
    public ApiResponse<Map<String, Object>> recalc(@PathVariable("snapshotId") Long snapshotId) {
        return ApiResponse.ok(forecastService.recalc(snapshotId, Long.valueOf(0)));
    }

    @GetMapping("/{snapshotId}")
    public ApiResponse<Map<String, Object>> get(@PathVariable("snapshotId") Long snapshotId) {
        return ApiResponse.ok(forecastService.recalc(snapshotId, Long.valueOf(0)));
    }

    /** 发布请求：entityType ∈ {JOB, SKILL}，horizonYears ∈ {1, 2}。 */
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
}
