package cn.njuit.data.interfaces.web;

import cn.njuit.data.application.analysis.StatService;
import cn.njuit.data.application.analysis.StatSnapshotSummary;
import cn.njuit.data.application.analysis.StatSnapshotView;
import cn.njuit.common.web.ApiResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 统计快照接口（实现来源：T032）。
 */
@RestController
@RequestMapping("/api/v1/stats")
public class StatController {

    private final StatService statService;

    public StatController(StatService statService) {
        this.statService = statService;
    }

    @PostMapping("/snapshots")
    public ApiResponse<StatSnapshotView> build(@RequestBody StatSnapshotRequest request) {
        return ApiResponse.ok(statService.build(request.getMetricCode(), request.getProvince(),
                request.getCity(), request.getWindowStart(), request.getWindowEnd(), request.getOperatorId()));
    }

    @GetMapping("/snapshots/{id}")
    public ApiResponse<StatSnapshotView> get(@PathVariable("id") Long id) {
        return ApiResponse.ok(statService.load(id));
    }

    @GetMapping("/snapshots")
    public ApiResponse<List<StatSnapshotSummary>> list() {
        return ApiResponse.ok(statService.list());
    }

    @DeleteMapping("/snapshots/{id}")
    public ApiResponse<Void> delete(@PathVariable("id") Long id) {
        statService.delete(id);
        return ApiResponse.ok();
    }

    /** 请求体：窗口日期用 ISO 格式（yyyy-MM-dd）。 */
    public static class StatSnapshotRequest {
        private String metricCode;
        private String province;
        private String city;
        private LocalDate windowStart;
        private LocalDate windowEnd;
        private Long operatorId;

        public String getMetricCode() {
            return metricCode;
        }

        public void setMetricCode(String metricCode) {
            this.metricCode = metricCode;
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

        public LocalDate getWindowStart() {
            return windowStart;
        }

        public void setWindowStart(LocalDate windowStart) {
            this.windowStart = windowStart;
        }

        public LocalDate getWindowEnd() {
            return windowEnd;
        }

        public void setWindowEnd(LocalDate windowEnd) {
            this.windowEnd = windowEnd;
        }

        public Long getOperatorId() {
            return operatorId;
        }

        public void setOperatorId(Long operatorId) {
            this.operatorId = operatorId;
        }
    }
}
