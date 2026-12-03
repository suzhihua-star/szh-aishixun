package cn.njuit.ai.interfaces.web;

import cn.njuit.ai.application.forecast.AlertService;
import cn.njuit.common.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 预警接口（实现来源：T054，AC-15）。
 *
 * <p>网关把 /api/v1/alerts 路由到 ai-service；关闭操作的执行人取自网关注入的 X-User-Id。
 */
@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        return ApiResponse.ok(alertService.list(status, limit));
    }

    @PostMapping("/{id}/close")
    public ApiResponse<Map<String, Object>> close(
            @PathVariable("id") Long id,
            @RequestBody CloseRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId) {
        return ApiResponse.ok(alertService.close(id, operatorId == null ? Long.valueOf(0L) : operatorId,
                request.getReason()));
    }

    /** 关闭请求：reason 必填，会写入 close_reason。 */
    public static class CloseRequest {
        private String reason;

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }
}
