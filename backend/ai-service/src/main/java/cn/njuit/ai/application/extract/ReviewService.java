package cn.njuit.ai.application.extract;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

/**
 * 抽取结果的人工复核：只有 PENDING 可操作，复核后同步 job_skill 的门控状态（AC-08）。
 *
 * <p>AI 按岗位抽取时通常没有现成 skill_id；复核通过即代表"这个候选技能被接受"，
 * 这里按技能名解析到技能库：已存在则复用，不存在则登记为 ACTIVE 技能（来源标记 AI 抽取），
 * 再补一条 job_skill 记录让统计可见（INV-04 仍要求人工点通过，不是自动生效）。
 *
 * <p>实现来源：T029；D-17 补充"通过即入库"。
 */
@Service
public class ReviewService {

    private final JdbcTemplate jdbcTemplate;
    /** job_skill / skill 属于 data_db；测试同库时前缀为空。 */
    private final String dataPrefix;

    public ReviewService(JdbcTemplate jdbcTemplate,
            @org.springframework.beans.factory.annotation.Value("${app.db.data-schema:data_db}") String dataSchema) {
        this.jdbcTemplate = jdbcTemplate;
        String schema = dataSchema == null ? "" : dataSchema.trim();
        this.dataPrefix = schema.isEmpty() ? "" : schema + ".";
    }

    /** 复核通过：登记/复用技能 → 补 job_skill → 结果置 APPROVED，stat_eligible 随生成列翻转。 */
    @Transactional
    public void approve(long resultId, long reviewerId) {
        Map<String, Object> row = requirePending(resultId);
        // 岗位重导后 id 会变，旧结果若直接写 job_skill 会触发外键 500；提前给出可操作的业务提示。
        if (!jobExists(toLong(row.get("job_id")))) {
            throw new IllegalArgumentException("岗位数据已更新，该条抽取结果已失效，请驳回后重新抽取");
        }
        Long skillId = resolveSkill(row, reviewerId);
        jdbcTemplate.update("UPDATE extract_result SET review_status = 'APPROVED', skill_id = ?, reviewed_by = ?,"
                        + " reviewed_at = CURRENT_TIMESTAMP(3) WHERE id = ?",
                skillId, Long.valueOf(reviewerId), Long.valueOf(resultId));
        syncJobSkill(row, skillId, "APPROVED", reviewerId, null);
    }

    /** 复核驳回：保留原文与原因，不进入统计。 */
    @Transactional
    public void reject(long resultId, long reviewerId, String note) {
        Map<String, Object> row = requirePending(resultId);
        jdbcTemplate.update("UPDATE extract_result SET review_status = 'REJECTED', reviewed_by = ?,"
                        + " reviewed_at = CURRENT_TIMESTAMP(3), review_note = ? WHERE id = ?",
                Long.valueOf(reviewerId), note, Long.valueOf(resultId));
        syncJobSkill(row, toLong(row.get("skill_id")), "REJECTED", reviewerId, note);
    }

    private Map<String, Object> requirePending(long resultId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT job_id, skill_id, posting_id, candidate_text, candidate_type, confidence, field_risk,"
                        + " model_version, review_status FROM extract_result WHERE id = ?",
                Long.valueOf(resultId));
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("抽取结果不存在：" + resultId);
        }
        Map<String, Object> row = rows.get(0);
        Object status = row.get("review_status");
        if (!"PENDING".equals(String.valueOf(status))) {
            throw new IllegalArgumentException("仅待复核结果可操作，当前状态：" + status);
        }
        return row;
    }

    /**
     * 解析候选技能：已有 skill_id 直接用；否则按名字查技能库，查不到就登记。
     * 名字按 trim + 截断 100 字符（skill_name 上限），空文本直接跳过。
     */
    private Long resolveSkill(Map<String, Object> row, long reviewerId) {
        Long skillId = toLong(row.get("skill_id"));
        if (skillId != null) {
            return skillId;
        }
        String name = row.get("candidate_text") == null ? "" : String.valueOf(row.get("candidate_text")).trim();
        if (name.isEmpty()) {
            return null;
        }
        if (name.length() > 100) {
            name = name.substring(0, 100);
        }
        List<Long> found = jdbcTemplate.queryForList(
                "SELECT id FROM " + dataPrefix + "skill WHERE skill_name = ? LIMIT 1", Long.class, name);
        if (!found.isEmpty()) {
            return found.get(0);
        }
        String type = String.valueOf(row.get("candidate_type"));
        if (!type.matches("TECH|TOOL|ENGINEERING|DOMAIN|GENERAL")) {
            type = "GENERAL";
        }
        String code = "SK-AI" + Integer.toHexString(name.hashCode()).toUpperCase();
        Long sourceId = jdbcTemplate.queryForObject(
                "SELECT COALESCE((SELECT id FROM " + dataPrefix + "data_source WHERE source_code = 'ZL2024'),"
                        + " (SELECT MIN(id) FROM " + dataPrefix + "data_source))", Long.class);
        if (sourceId == null) {
            return null;
        }
        final String finalName = name;
        final String finalType = type;
        final String finalCode = code;
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO " + dataPrefix + "skill (skill_code, skill_name, skill_type, category_code,"
                            + " definition, status, source_id, imported_at, imported_by, version_no)"
                            + " VALUES (?, ?, ?, 'AI_EXTRACT', 'AI 抽取复核通过自动登记', 'ACTIVE', ?, CURRENT_TIMESTAMP(3), ?, 1)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, finalCode);
            ps.setString(2, finalName);
            ps.setString(3, finalType);
            ps.setLong(4, sourceId.longValue());
            ps.setLong(5, reviewerId);
            return ps;
        }, keys);
        return keys.getKey() == null ? null : Long.valueOf(keys.getKey().longValue());
    }

    private void syncJobSkill(Map<String, Object> row, Long skillId, String reviewStatus, long reviewerId, String note) {
        Long jobId = toLong(row.get("job_id"));
        Long postingId = toLong(row.get("posting_id"));
        if (jobId == null || skillId == null || !jobExists(jobId)) {
            // 岗位已不存在时无 job_skill 可同步；驳回仍要保留结果本身。
            return;
        }
        Object confidence = row.get("confidence");
        String risk = String.valueOf(row.get("field_risk"));
        String modelVersion = row.get("model_version") == null ? null : String.valueOf(row.get("model_version"));
        // posting_id 为 NULL 时唯一键不生效，先查再插，避免重复复核产生重复行。
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + dataPrefix + "job_skill WHERE job_id = ? AND skill_id = ? AND posting_id <=> ?",
                Integer.class, jobId, skillId, postingId);
        if (exists != null && exists.intValue() > 0) {
            jdbcTemplate.update("UPDATE " + dataPrefix + "job_skill SET review_status = ?, reviewed_by = ?,"
                            + " reviewed_at = CURRENT_TIMESTAMP(3), review_note = ?"
                            + " WHERE job_id = ? AND skill_id = ? AND posting_id <=> ?",
                    reviewStatus, Long.valueOf(reviewerId), note, jobId, skillId, postingId);
            return;
        }
        jdbcTemplate.update("INSERT INTO " + dataPrefix + "job_skill (job_id, skill_id, posting_id, requirement_level,"
                        + " extract_source, confidence, field_risk, review_status, review_note, model_version,"
                        + " reviewed_by, reviewed_at)"
                        + " VALUES (?, ?, ?, 'MENTION', 'AI', ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP(3))",
                jobId, skillId, postingId, confidence, risk, reviewStatus, note, modelVersion, Long.valueOf(reviewerId));
    }

    private Long toLong(Object value) {
        return value == null ? null : Long.valueOf(((Number) value).longValue());
    }

    private boolean jobExists(Long jobId) {
        if (jobId == null) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + dataPrefix + "job WHERE id = ?", Integer.class, jobId);
        return count != null && count.intValue() > 0;
    }
}
