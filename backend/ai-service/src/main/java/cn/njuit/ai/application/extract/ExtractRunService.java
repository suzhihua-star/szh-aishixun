package cn.njuit.ai.application.extract;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按需触发一次 AI 抽取：挑选尚无抽取结果的岗位 → 入队 → 同步跑完这条任务。
 *
 * <p>实现来源：REQ-08（智能抽取）、AC-07。演示环境用同步执行换取「点一下就能看到
 * 复核结果」的体验；生产可改由 XXL-Job 定时调用 {@link #run(int, long)}。
 *
 * <p>注意：抽取结果一律以 field_risk=KEY 写入，必须人工复核后才进入统计（INV-04）。
 */
@Service
public class ExtractRunService {

    private final JdbcTemplate jdbcTemplate;
    private final ExtractTaskService taskService;
    private final ExtractWorker worker;
    private final String dataPrefix;
    private final String modelVersion;

    public ExtractRunService(JdbcTemplate jdbcTemplate, ExtractTaskService taskService, ExtractWorker worker,
            @Value("${app.db.data-schema:data_db}") String dataSchema,
            @Value("${ai.gateway.provider:stub}") String provider,
            @Value("${ai.mimo.model:mimo-v2.6-flash}") String mimoModel) {
        this.jdbcTemplate = jdbcTemplate;
        this.taskService = taskService;
        this.worker = worker;
        String schema = dataSchema == null ? "" : dataSchema.trim();
        this.dataPrefix = schema.isEmpty() ? "" : schema + ".";
        // 模型版本写进 extract_result，便于 AC-26 重放；stub 也保留可辨识版本号。
        this.modelVersion = "mimo".equalsIgnoreCase(provider) ? mimoModel : "stub-v1";
    }

    /**
     * @param limit 本次抽取的岗位数（1..50）
     * @return taskId / requested / processed / failed / pending / modelVersion
     */
    public Map<String, Object> run(int limit, long operatorId) {
        if (limit < 1 || limit > 50) {
            throw new IllegalArgumentException("单次抽取岗位数需在 1..50 之间");
        }
        List<Long> jobIds = jdbcTemplate.queryForList(
                "SELECT j.id FROM " + dataPrefix + "job j WHERE NOT EXISTS ("
                        + " SELECT 1 FROM extract_result er WHERE er.job_id = j.id)"
                        + " ORDER BY j.id DESC LIMIT ?",
                Long.class, Integer.valueOf(limit));
        if (jobIds.isEmpty()) {
            throw new IllegalStateException("没有待抽取的岗位：所有岗位都已有抽取结果");
        }

        long taskId = taskService.enqueue(jobIds, modelVersion, operatorId);
        // 队列里可能积压更早的任务：循环领取，直到本次任务收尾或没有可领任务。
        for (int i = 0; i < 60; i++) {
            String status = taskStatus(taskId);
            if (!"QUEUED".equals(status) && !"RUNNING".equals(status)) {
                break;
            }
            if (!worker.runOnce()) {
                break;
            }
        }

        Map<String, Object> task = jdbcTemplate.queryForMap(
                "SELECT status, total_count, processed_count, failed_count FROM extract_task WHERE id = ?",
                Long.valueOf(taskId));
        String status = String.valueOf(task.get("status"));
        if ("QUEUED".equals(status) || "RUNNING".equals(status) || "FAILED".equals(status)) {
            // 网关不可用时 Worker 会写 error_message；仍排队时把原因回传，避免前端只看到模糊失败。
            List<String> reasons = jdbcTemplate.queryForList(
                    "SELECT error_message FROM extract_task WHERE id = ?", String.class, Long.valueOf(taskId));
            String reason = reasons.isEmpty() || reasons.get(0) == null
                    ? "任务仍在队列中（可能被更早的待处理任务占用）" : reasons.get(0);
            throw new IllegalStateException("AI 抽取未完成（任务 " + taskId + " 状态 " + status + "）：" + reason
                    + "。请确认以 AI_PROVIDER=mimo、MIMO_API_KEY=... 启动 ai-service。");
        }
        Integer pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM extract_result WHERE review_status = 'PENDING'", Integer.class);

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("taskId", Long.valueOf(taskId));
        result.put("requested", Integer.valueOf(jobIds.size()));
        result.put("status", status);
        result.put("processed", task.get("processed_count"));
        result.put("failed", task.get("failed_count"));
        result.put("pending", pending);
        result.put("modelVersion", modelVersion);
        return result;
    }

    private String taskStatus(long taskId) {
        List<String> rows = jdbcTemplate.queryForList(
                "SELECT status FROM extract_task WHERE id = ?", String.class, Long.valueOf(taskId));
        return rows.isEmpty() ? "MISSING" : rows.get(0);
    }
}
