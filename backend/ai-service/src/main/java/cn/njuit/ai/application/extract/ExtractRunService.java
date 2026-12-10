package cn.njuit.ai.application.extract;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 按需触发一次 AI 抽取：挑选尚无抽取结果的岗位 → 入队 → 后台跑完这条任务。
 *
 * <p>实现来源：REQ-08（智能抽取）、AC-07。页面点击只入队并立刻返回 taskId，
 * 由单线程后台执行器顺序处理所有排队任务；前端轮询 {@link #status(long)} 展示进度。
 * 这样 20 个岗位跑一两分钟也不会撞到浏览器/网关的请求超时。
 *
 * <p>注意：抽取结果一律以 field_risk=KEY 写入，必须人工复核后才进入统计（INV-04）。
 */
@Service
public class ExtractRunService {

    private static final Logger log = LoggerFactory.getLogger(ExtractRunService.class);

    private final JdbcTemplate jdbcTemplate;
    private final ExtractTaskService taskService;
    private final ExtractWorker worker;
    private final String dataPrefix;
    private final String modelVersion;
    /** 单线程即可：同一时刻只允许一个 run 消费任务，避免同一岗位被并发写入。 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "extract-run");
        thread.setDaemon(true);
        return thread;
    });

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
     * 入队并在后台开始消费，立即返回。
     *
     * @param limit 本次抽取的岗位数（1..50）
     * @return taskId / requested / status / modelVersion
     */
    public Map<String, Object> submit(int limit, long operatorId) {
        return submit(limit, null, null, operatorId);
    }

    /**
     * 按区域选题：只挑该省/市下尚无抽取结果的岗位，便于按区域做统计快照演示。
     */
    public Map<String, Object> submit(int limit, String province, String city, long operatorId) {
        if (limit < 1 || limit > 50) {
            throw new IllegalArgumentException("单次抽取岗位数需在 1..50 之间");
        }
        StringBuilder sql = new StringBuilder("SELECT DISTINCT j.id FROM " + dataPrefix + "job j")
                .append(" JOIN ").append(dataPrefix).append("job_posting jp ON jp.job_id = j.id")
                .append(" WHERE NOT EXISTS (SELECT 1 FROM extract_result er WHERE er.job_id = j.id)");
        List<Object> args = new java.util.ArrayList<Object>();
        if (province != null && !province.trim().isEmpty()) {
            sql.append(" AND (jp.region_province = ? OR jp.region_province = CONCAT(?, '省')")
                    .append(" OR jp.region_province = CONCAT(?, '市') OR jp.region_province = CONCAT(?, '自治区'))");
            for (int i = 0; i < 4; i++) {
                args.add(province.trim());
            }
        }
        if (city != null && !city.trim().isEmpty()) {
            sql.append(" AND (jp.region_city = ? OR jp.region_city = CONCAT(?, '市'))");
            args.add(city.trim());
            args.add(city.trim());
        }
        sql.append(" ORDER BY j.id DESC LIMIT ?");
        args.add(Integer.valueOf(limit));
        List<Long> jobIds = jdbcTemplate.queryForList(sql.toString(), Long.class, args.toArray());
        if (jobIds.isEmpty()) {
            throw new IllegalStateException("没有待抽取的岗位：所有岗位都已有抽取结果");
        }
        long taskId = taskService.enqueue(jobIds, modelVersion, operatorId);
        executor.submit(this::drain);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("taskId", Long.valueOf(taskId));
        result.put("requested", Integer.valueOf(jobIds.size()));
        result.put("status", "QUEUED");
        result.put("modelVersion", modelVersion);
        return result;
    }

    /**
     * 同步版本：入队并等待任务收尾，供脚本/测试使用；页面用 {@link #submit(int, long)}。
     */
    public Map<String, Object> run(int limit, long operatorId) {
        Map<String, Object> submitted = submit(limit, operatorId);
        long taskId = ((Number) submitted.get("taskId")).longValue();
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(180);
        while (System.currentTimeMillis() < deadline) {
            Map<String, Object> current = status(taskId);
            String status = String.valueOf(current.get("status"));
            if ("SUCCEEDED".equals(status) || "FAILED".equals(status)) {
                return current;
            }
            try {
                Thread.sleep(300L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        Map<String, Object> current = status(taskId);
        throw new IllegalStateException("AI 抽取未完成（任务 " + taskId + " 状态 " + current.get("status") + "）："
                + current.get("error")
                + "。请确认以 AI_PROVIDER=mimo、MIMO_API_KEY=... 启动 ai-service。");
    }

    /** 任务进度：requested/processed 按岗位计，pending 为待复核候选总数。 */
    public Map<String, Object> status(long taskId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, status, total_count, processed_count, failed_count, model_version, error_message"
                        + " FROM extract_task WHERE id = ?", Long.valueOf(taskId));
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        if (rows.isEmpty()) {
            result.put("taskId", Long.valueOf(taskId));
            result.put("status", "MISSING");
            return result;
        }
        Map<String, Object> row = rows.get(0);
        Integer pending = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM extract_result WHERE review_status = 'PENDING'", Integer.class);
        result.put("taskId", row.get("id"));
        result.put("status", row.get("status"));
        result.put("requested", row.get("total_count"));
        result.put("processed", row.get("processed_count"));
        result.put("failed", row.get("failed_count"));
        result.put("pending", pending);
        result.put("modelVersion", row.get("model_version"));
        result.put("error", row.get("error_message"));
        return result;
    }

    /** 后台消费：最多处理 60 条排队任务，避免异常情况下无限占用；失败任务不影响后续。 */
    private void drain() {
        try {
            for (int i = 0; i < 60; i++) {
                if (!worker.runOnce()) {
                    return;
                }
            }
        } catch (RuntimeException ex) {
            log.warn("后台抽取批次中断：{}", ex.getMessage());
        }
    }
}
