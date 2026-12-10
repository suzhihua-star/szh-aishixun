package cn.njuit.ai.application.extract;

import cn.njuit.ai.domain.ai.AiGateway;
import cn.njuit.common.web.TraceId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 单实例抽取 Worker：领取任务 → 调 AiGateway → 写结果 → 收尾。
 *
 * <p>实现来源：T030。
 *
 * <p>失败策略（RSK-03）：网关超时或 5xx 时一条结果都不写，任务退回 QUEUED、
 * failed_count + 1 并记录原因，等待下一轮重试或人工介入。
 */
@Component
public class ExtractWorker {

    private static final Logger log = LoggerFactory.getLogger(ExtractWorker.class);

    /** 单实例 Worker 标识；多实例部署时由配置注入（D-09）。 */
    private final String workerId = "worker-" + java.util.UUID.randomUUID().toString().substring(0, 8);

    private final ExtractTaskService taskService;
    private final AiGateway aiGateway;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    /** job/skill 属于 data_db；测试同库时前缀为空。 */
    private final String dataPrefix;

    public ExtractWorker(ExtractTaskService taskService, AiGateway aiGateway,
                         JdbcTemplate jdbcTemplate, ObjectMapper objectMapper,
                         @org.springframework.beans.factory.annotation.Value("${app.db.data-schema:data_db}") String dataSchema) {
        this.taskService = taskService;
        this.aiGateway = aiGateway;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        String schema = dataSchema == null ? "" : dataSchema.trim();
        this.dataPrefix = schema.isEmpty() ? "" : schema + ".";
    }

    /**
     * 处理一条排队任务；没有可领取任务时返回 false。
     */
    public boolean runOnce() {
        Long taskId = taskService.claimNext(workerId, 300);
        if (taskId == null) {
            return false;
        }
        Map<String, Object> task = jdbcTemplate.queryForMap(
                "SELECT target_scope, model_version, operator_id FROM extract_task WHERE id = ?", taskId);
        List<Long> jobIds = readJobIds(String.valueOf(task.get("target_scope")));
        String modelVersion = task.get("model_version") == null ? "unknown" : String.valueOf(task.get("model_version"));
        long operatorId = ((Number) task.get("operator_id")).longValue();

        int processed = 0;
        int failed = 0;
        try {
            for (Long jobId : jobIds) {
                // 每个岗位处理前续租；续租失败说明租约已被回收，立即停止以免重复写入
                if (!taskService.heartbeat(taskId.longValue(), workerId, 300)) {
                    log.warn("租约已丢失，停止处理 taskId={} worker={}", taskId, workerId);
                    return false;
                }
                String text = jobText(jobId.longValue());
                if (text == null || text.trim().isEmpty()) {
                    failed++;
                    continue;
                }
                AiGateway.ExtractionResponse response = aiGateway.extract(
                        new AiGateway.ExtractionRequest(jobId.longValue(), text, modelVersion, TraceId.current()));
                for (AiGateway.ExtractedCandidate candidate : response.getCandidates()) {
                    Long skillId = findSkillId(candidate.getText());
                    // 技能属于关键字段：一律等待人工复核（INV-04）
                    taskService.recordResult(taskId.longValue(), jobId.longValue(), null,
                            candidate.getText(), skillId, candidate.getCandidateType(),
                            Double.valueOf(candidate.getConfidence()), "KEY", response.getModelVersion(), operatorId);
                }
                processed++;
                taskService.advance(taskId.longValue());
            }
            taskService.finish(taskId.longValue(), processed, failed);
            return true;
        } catch (AiGateway.GatewayUnavailableException ex) {
            log.warn("抽取网关不可用，任务退回队列 taskId={} traceId={}：{}", taskId, TraceId.current(), ex.getMessage());
            // 网关未配置/不可达通常不是瞬时故障：连续 3 次失败直接置 FAILED，避免长期占住队首
            // 让后续任务永远领不到（runOnce 以「队首任务处理失败」返回 false）。
            jdbcTemplate.update("UPDATE extract_task SET status = CASE WHEN failed_count + 1 >= 3 THEN 'FAILED' ELSE 'QUEUED' END,"
                            + " error_message = ?, failed_count = failed_count + 1, started_at = NULL,"
                            + " worker_id = NULL, lease_until = NULL, heartbeat_at = NULL WHERE id = ?",
                    truncate(ex.getMessage()), taskId);
            // 已经领取并处理过任务：返回 true 让调用方继续领取下一条（否则队首失败会饿死后续任务）。
            return true;
        }
    }

    private List<Long> readJobIds(String json) {
        List<Long> ids = new ArrayList<Long>();
        try {
            JsonNode node = objectMapper.readTree(json);
            JsonNode array = node.path("jobIds");
            if (array.isArray()) {
                for (JsonNode item : array) {
                    ids.add(Long.valueOf(item.asLong()));
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("任务范围不是合法 JSON：" + json, ex);
        }
        return ids;
    }

    /**
     * 岗位描述在 job 表（FIELD-047），job_posting 只承载单条招聘需求；
     * 描述为空时退化为岗位名，仍不足以抽取则跳过该岗位。
     */
    private String jobText(long jobId) {
        List<String> rows = jdbcTemplate.queryForList(
                "SELECT description FROM " + dataPrefix + "job WHERE id = ?", String.class, Long.valueOf(jobId));
        if (!rows.isEmpty() && rows.get(0) != null && !rows.get(0).trim().isEmpty()) {
            return rows.get(0);
        }
        List<String> names = jdbcTemplate.queryForList(
                "SELECT job_name FROM " + dataPrefix + "job WHERE id = ?", String.class, Long.valueOf(jobId));
        return names.isEmpty() ? null : names.get(0);
    }

    private Long findSkillId(String name) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM " + dataPrefix + "skill WHERE skill_name = ? AND status = 'ACTIVE' LIMIT 1", Long.class, name);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }
}
