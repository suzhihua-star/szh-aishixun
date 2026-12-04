package cn.njuit.system.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.system.application.audit.AuditService;
import cn.njuit.system.application.system.AuthorizationService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计查询与报表导出（AC-20 / AC-22）。
 *
 * <p>审计员只读；导出动作本身也写审计。实现来源：T044。</p>
 */
@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditService auditService;
    private final AuthorizationService authorizationService;

    public AuditController(AuditService auditService, AuthorizationService authorizationService) {
        this.auditService = auditService;
        this.authorizationService = authorizationService;
    }

    @GetMapping("/logs")
    public ApiResponse<List<Map<String, Object>>> logs(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId) {
        authorizationService.require(operatorId == null ? 0L : operatorId,
                "audit_view", "AUDIT_LOG", "*");
        return ApiResponse.ok(auditService.query(userId, eventType, result, from, to, limit, offset));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestHeader(value = "X-User-Name", required = false) String username,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId) {
        authorizationService.require(operatorId == null ? 0L : operatorId,
                "audit_export", "AUDIT_LOG", "*");
        String operator = username == null || username.isEmpty() ? "system" : username;
        String csv = auditService.exportCsv(from, to, operator);
        String fileName = "audit_" + from + "_" + to + ".csv";
        byte[] body = ("\uFEFF" + csv).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }
}
