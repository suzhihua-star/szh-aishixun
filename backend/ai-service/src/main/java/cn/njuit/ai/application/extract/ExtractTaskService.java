package cn.njuit.ai.application.extract;

import cn.njuit.ai.domain.extract.EligibilityDecision;
import cn.njuit.ai.domain.extract.EligibilityPolicy;
import cn.njuit.ai.domain.extract.ExtractionReviewStatus;
import cn.njuit.ai.domain.extract.RiskLevel;
import cn.njuit.ai.infrastructure.prompt.PromptRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 抽取任务的排队、原子领取与结果写入（AC-08、INV-04）。
 *
 * <p>实现来源：T029。
 *
 * <p>并发边界：领取用「先查后条件更新」的 CAS，只有把 QUEUED 改成 RUNNING 的那个
 * Worker 才能处理该任务，其他 Worker 拿到空并继续轮询。
 */
@Service
public class ExtractTaskService {

    private static final DateTimeFormatter TASK_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final AtomicInteger SEQ = new AtomicInteger();

    /** 与 constitution P4 一致的自动生效阈值。 */
    private static final double AUTO_APPROVE_THRESHOLD = 0.80;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final PromptRegistry promptRegistry;
    /** job_skill 属于 data_db（db-design §4.1）；测试同库时前缀为空。 */
    private final String dataPrefix;
    private final EligibilityPolicy eligibilityPolicy = new EligibilityPolicy(AUTO_APPROVE_THRESHOLD);

    public ExtractTaskService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, PromptRegistry promptRegistry,
            @Value("${app.db.data-schema:data_db}") String dataSchema) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.promptRegistry = promptRegistry;
        String schema = dataSchema == null ? "" : dataSchema.trim();
        this.dataPrefix = schema.isEmpty() ? "" : schema + ".";
    }

    /** 入队一次抽取，target_scope 记录本次覆盖的岗位范围。 */
    @Transactional
    public long enqueue(List<Long> jobIds, String modelVersion, long operatorId) {
        if (jobIds == null || jobIds.isEmpty()) {
            throw new IllegalArgumentException("抽取范围不能为空");
        }
        String taskNo = "TSK" + LocalDateTime.now().format(TASK_NO_FORMAT)
                + String.format("%04d", Integer.valueOf(SEQ.incrementAndGet() % 10000));
        Map<String, Object> scope = new LinkedHashMap<String, Object>();
        scope.put("jobIds", jobIds);

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO extract_task (task_no, task_type, target_scope, model_version, status,"
                            + " total_count, processed_count, failed_count, operator_id)"
                            + " VALUES (?, 'SKILL_EXTRACT', ?, ?, 'QUEUED', ?, 0, 0, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, taskNo);
            ps.setString(2, toJson(scope));
            ps.setString(3, modelVersion);
            ps.setInt(4, jobIds.size());
            ps.setLong(5, operatorId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("抽取任务写入失败：未取得自增主键");
        }
        return key.longValue();
    }

    /** 原子领取一条排队任务；没有可领取任务时返回 null。 */
    @Transactional
    public Long claimNext() {
        return claimNext("worker-" + java.util.UUID.randomUUID().toString().substring(0, 8), 300);
    }

    /**
     * 带租约的领取（D-09）：QUEUED 或租约已过期的 RUNNING 都可被领取；
     * 只有条件更新成功的 Worker 才持有任务。
     */
    @Transactional
    public Long claimNext(String workerId, int leaseSeconds) {
        List<Long> candidates = jdbcTemplate.queryForList(
                "SELECT id FROM extract_task WHERE status = 'QUEUED'"
                        + " OR (status = 'RUNNING' AND lease_until IS NOT NULL AND lease_until < NOW(3))"
                        + " ORDER BY id LIMIT 1", Long.class);
        if (candidates.isEmpty()) {
            return null;
        }
        Long taskId = candidates.get(0);
        int updated = jdbcTemplate.update("UPDATE extract_task SET status = 'RUNNING',"
                + " started_at = COALESCE(started_at, CURRENT_TIMESTAMP(3)),"
                + " worker_id = ?, heartbeat_at = CURRENT_TIMESTAMP(3),"
                + " lease_until = DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL ? SECOND)"
                + " WHERE id = ? AND (status = 'QUEUED'"
                + " OR (status = 'RUNNING' AND lease_until IS NOT NULL AND lease_until < NOW(3)))",
                workerId, Integer.valueOf(leaseSeconds), taskId);
        return updated == 1 ? taskId : null;
    }

    /** 心跳续租；返回 false 表示租约已丢失（应停止处理并重新排队）。 */
    @Transactional
    public boolean heartbeat(long taskId, String workerId, int leaseSeconds) {
        int updated = jdbcTemplate.update("UPDATE extract_task SET heartbeat_at = CURRENT_TIMESTAMP(3),"
                + " lease_until = DATE_ADD(CURRENT_TIMESTAMP(3), INTERVAL ? SECOND)"
                + " WHERE id = ? AND worker_id = ? AND status = 'RUNNING'",
                Integer.valueOf(leaseSeconds), Long.valueOf(taskId), workerId);
        return updated == 1;
    }

    /** 回收过期租约，把任务退回队列并累加失败次数。 */
    @Transactional
    public int reclaimExpired() {
        return jdbcTemplate.update("UPDATE extract_task SET status = 'QUEUED', worker_id = NULL,"
                + " lease_until = NULL, failed_count = failed_count + 1"
                + " WHERE status = 'RUNNING' AND lease_until IS NOT NULL AND lease_until < NOW(3)");
    }

    /**
     * 写入一条抽取结果，并根据字段风险与置信度决定复核状态（INV-04）。
     *
     * <p>未显式给出提示词版本时取注册表中的当前版本，保证每条结果都能回答「用哪版提示词抽的」（AC-26）。
     */
    @Transactional
    public long recordResult(long taskId, long jobId, Long postingId, String candidateText, Long skillId,
                             String candidateType, Double confidence, String fieldRisk,
                             String modelVersion, long operatorId) {
        return recordResult(taskId, jobId, postingId, candidateText, skillId, candidateType, confidence,
                fieldRisk, modelVersion, operatorId,
                promptRegistry.currentVersion("job-skill-extract"), null);
    }

    /**
     * 写入一条抽取结果，并显式记下提示词版本与输入指纹，供按版本重放（AC-26）。
     */
    @Transactional
    public long recordResult(long taskId, long jobId, Long postingId, String candidateText, Long skillId,
                             String candidateType, Double confidence, String fieldRisk,
                             String modelVersion, long operatorId,
                             String promptVersion, String inputHash) {
        RiskLevel risk = "LOW".equalsIgnoreCase(fieldRisk) ? RiskLevel.LOW : RiskLevel.KEY;
        EligibilityDecision decision = eligibilityPolicy.decide(risk, confidence, modelVersion, false);
        ExtractionReviewStatus reviewStatus = decision.reviewStatus();

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO extract_result (task_id, job_id, posting_id, candidate_text, skill_id,"
                            + " candidate_type, confidence, field_risk, review_status, model_version,"
                            + " prompt_version, input_hash)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, taskId);
            ps.setLong(2, jobId);
            if (postingId == null) {
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setLong(3, postingId.longValue());
            }
            ps.setString(4, candidateText);
            if (skillId == null) {
                ps.setNull(5, java.sql.Types.BIGINT);
            } else {
                ps.setLong(5, skillId.longValue());
            }
            ps.setString(6, candidateType);
            if (confidence == null) {
                ps.setNull(7, java.sql.Types.DECIMAL);
            } else {
                ps.setDouble(7, confidence.doubleValue());
            }
            ps.setString(8, risk.name());
            ps.setString(9, reviewStatus.name());
            ps.setString(10, modelVersion);
            ps.setString(11, promptVersion);
            if (inputHash == null) {
                ps.setNull(12, java.sql.Types.CHAR);
            } else {
                ps.setString(12, inputHash);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("抽取结果写入失败：未取得自增主键");
        }
        long resultId = key.longValue();

        if (skillId != null) {
            upsertJobSkill(jobId, skillId.longValue(), postingId, reviewStatus, confidence, risk, modelVersion);
        }
        // 进度按「岗位」推进（见 advance）：一条岗位会产出多条技能候选，按候选计数会让 20 个岗位显示成 67/20。
        return resultId;
    }

    /** 任务收尾：写入成功/失败计数与结束时间。 */
    @Transactional
    public void finish(long taskId, int processed, int failed) {
        int updated = jdbcTemplate.update("UPDATE extract_task SET status = 'SUCCEEDED',"
                        + " processed_count = ?, failed_count = ?, finished_at = CURRENT_TIMESTAMP(3),"
                        + " worker_id = NULL, lease_until = NULL, heartbeat_at = NULL"
                        + " WHERE id = ? AND status = 'RUNNING'",
                Integer.valueOf(processed), Integer.valueOf(failed), Long.valueOf(taskId));
        if (updated != 1) {
            throw new IllegalArgumentException("任务不处于运行中，无法收尾：" + taskId);
        }
    }

    /** 进度按岗位推进：调用方在一条岗位处理完时调用一次。 */
    public void advance(long taskId) {
        jdbcTemplate.update("UPDATE extract_task SET processed_count = processed_count + 1 WHERE id = ?",
                Long.valueOf(taskId));
    }

    private void upsertJobSkill(long jobId, long skillId, Long postingId, ExtractionReviewStatus reviewStatus,
                                Double confidence, RiskLevel risk, String modelVersion) {
        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + dataPrefix + "job_skill WHERE job_id = ? AND skill_id = ? AND posting_id <=> ?",
                Integer.class, Long.valueOf(jobId), Long.valueOf(skillId), postingId);
        if (existing != null && existing.intValue() > 0) {
            jdbcTemplate.update("UPDATE " + dataPrefix + "job_skill SET review_status = ?, confidence = ?,"
                            + " model_version = ?, field_risk = ? WHERE job_id = ? AND skill_id = ? AND posting_id <=> ?",
                    reviewStatus.name(), confidence, modelVersion, risk.name(),
                    Long.valueOf(jobId), Long.valueOf(skillId), postingId);
            return;
        }
        jdbcTemplate.update("INSERT INTO " + dataPrefix + "job_skill (job_id, skill_id, posting_id, extract_source,"
                        + " confidence, model_version, field_risk, review_status)"
                        + " VALUES (?, ?, ?, 'AI', ?, ?, ?, ?)",
                Long.valueOf(jobId), Long.valueOf(skillId), postingId, confidence, modelVersion,
                risk.name(), reviewStatus.name());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("任务范围序列化失败", ex);
        }
    }

    /**
     * 待复核结果列表（复核页，T052）：默认按置信度倒序，KEY 字段排前。
     */
    @Transactional(readOnly = true)
    public List<PendingResultRow> listByReviewStatus(String status, int limit) {
        String normalized = (status == null || status.trim().isEmpty()) ? "PENDING" : status.trim();
        int capped = Math.max(1, Math.min(limit, 200));
        return jdbcTemplate.query(
                "SELECT id, task_id, job_id, posting_id, candidate_text, skill_id, candidate_type,"
                        + " confidence, field_risk, review_status, model_version"
                        + " FROM extract_result WHERE review_status = ?"
                        + " ORDER BY CASE field_risk WHEN 'KEY' THEN 0 ELSE 1 END, confidence DESC, id"
                        + " LIMIT ?",
                new Object[]{normalized, Integer.valueOf(capped)},
                new org.springframework.jdbc.core.RowMapper<PendingResultRow>() {
                    @Override
                    public PendingResultRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
                        PendingResultRow row = new PendingResultRow();
                        row.setId(rs.getLong("id"));
                        row.setTaskId(rs.getLong("task_id"));
                        row.setJobId(rs.getLong("job_id"));
                        long postingId = rs.getLong("posting_id");
                        row.setPostingId(rs.wasNull() ? null : Long.valueOf(postingId));
                        row.setCandidateText(rs.getString("candidate_text"));
                        long skillId = rs.getLong("skill_id");
                        row.setSkillId(rs.wasNull() ? null : Long.valueOf(skillId));
                        row.setCandidateType(rs.getString("candidate_type"));
                        row.setConfidence(rs.getString("confidence"));
                        row.setFieldRisk(rs.getString("field_risk"));
                        row.setReviewStatus(rs.getString("review_status"));
                        row.setModelVersion(rs.getString("model_version"));
                        return row;
                    }
                });
    }
}