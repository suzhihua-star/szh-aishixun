package cn.njuit.system.application.system;

import cn.njuit.system.application.audit.AuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 每日巡检（T065 / ARCH-D4）：发现数据长期停在中间态、版本链孤儿等「静默坏账」。
 *
 * <p>检查项：
 * <ul>
 *   <li>ORPHAN_VERSION：record_version 指向的招聘需求已不存在；</li>
 *   <li>STALLED_BATCH：导入批次长时间停在 VALIDATING/REVIEWING；</li>
 *   <li>LONG_FORECAST：预测快照长时间停在 BUILDING。</li>
 * </ul>
 *
 * <p>结果写审计（event=INSPECTION），按严重级别区分：命中项 WARN，全部正常 INFO。
 * 单次执行失败不抛出，避免拖垮调度器，但会记录 ERROR 日志。</p>
 */
@Component
public class InspectionJob {

    private static final Logger LOG = LoggerFactory.getLogger(InspectionJob.class);

    private static final int STALLED_BATCH_HOURS = 2;
    private static final int LONG_FORECAST_HOURS = 1;

    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public InspectionJob(JdbcTemplate jdbc, AuditService auditService, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(cron = "${app.inspection.cron:0 0 2 * * *}")
    public void scheduled() {
        try {
            runOnce();
        } catch (RuntimeException ex) {
            LOG.error("巡检执行失败", ex);
        }
    }

    /** 供测试与手工触发；返回本次发现项。 */
    public List<Finding> runOnce() {
        List<Finding> findings = new ArrayList<Finding>();
        appendOrphanVersions(findings);
        appendStalledBatches(findings);
        appendLongForecasts(findings);
        record(findings);
        return findings;
    }

    private void appendOrphanVersions(List<Finding> findings) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM data_db.record_version rv"
                        + " WHERE rv.entity_type = 'POSTING'"
                        + " AND NOT EXISTS (SELECT 1 FROM data_db.job_posting p WHERE p.id = rv.entity_id)",
                Integer.class);
        if (count != null && count > 0) {
            findings.add(new Finding("ORPHAN_VERSION", "WARN", count,
                    count + " 条版本记录指向的招聘需求已不存在"));
        }
    }

    private void appendStalledBatches(List<Finding> findings) {
        LocalDateTime threshold = LocalDateTime.now().minusHours(STALLED_BATCH_HOURS);
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM data_db.import_batch"
                        + " WHERE status IN ('VALIDATING','REVIEWING') AND created_at < ?",
                Integer.class, threshold);
        if (count != null && count > 0) {
            findings.add(new Finding("STALLED_BATCH", "WARN", count,
                    count + " 个批次超过 " + STALLED_BATCH_HOURS + " 小时未完成"));
        }
    }

    private void appendLongForecasts(List<Finding> findings) {
        LocalDateTime threshold = LocalDateTime.now().minusHours(LONG_FORECAST_HOURS);
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_db.forecast_snapshot"
                        + " WHERE status = 'BUILDING' AND created_at < ?",
                Integer.class, threshold);
        if (count != null && count > 0) {
            findings.add(new Finding("LONG_FORECAST", "WARN", count,
                    count + " 个预测快照超过 " + LONG_FORECAST_HOURS + " 小时仍在构建"));
        }
    }

    private void record(List<Finding> findings) {
        String result = findings.isEmpty() ? "INFO" : "WARN";
        Map<String, Object> detail = new LinkedHashMap<String, Object>();
        detail.put("findings", findings);
        detail.put("checkedAt", LocalDateTime.now().toString());
        String json;
        try {
            json = objectMapper.writeValueAsString(detail);
        } catch (Exception ex) {
            json = "{\"findings\":[]}";
        }
        // audit_log.event_type 为固定枚举，巡检归入 OTHER，用 object_type=INSPECTION 区分
        auditService.record("OTHER", "SUCCESS", 1L, "system", "INSPECTION", "daily", json);
        if (findings.isEmpty()) {
            LOG.info("巡检完成：未发现异常");
        } else {
            LOG.warn("巡检完成：{} 项异常，首项 {}-{}", findings.size(), findings.get(0).getCode(),
                    findings.get(0).getMessage());
        }
    }

    /** 单项发现。 */
    public static class Finding {
        private final String code;
        private final String level;
        private final int count;
        private final String message;

        public Finding(String code, String level, int count, String message) {
            this.code = code;
            this.level = level;
            this.count = count;
            this.message = message;
        }

        public String getCode() {
            return code;
        }

        public String getLevel() {
            return level;
        }

        public int getCount() {
            return count;
        }

        public String getMessage() {
            return message;
        }
    }
}
