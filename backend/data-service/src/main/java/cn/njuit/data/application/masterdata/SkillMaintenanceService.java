package cn.njuit.data.application.masterdata;

import cn.njuit.data.persistence.SkillMapper;
import cn.njuit.data.persistence.SkillRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 技能修正、同义合并与引用迁移（AC-10、AC-11）。
 *
 * <p>实现来源：T027。
 *
 * <p>事务边界：一次修正或合并的全部写入（主表、引用迁移、版本记录）在同一事务内，
 * 任一步失败整体回滚；合并为单事务，引用迁移与版本记录同提交。
 */
@Service
public class SkillMaintenanceService {

    private final SkillMapper skillMapper;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public SkillMaintenanceService(SkillMapper skillMapper, JdbcTemplate jdbcTemplate,
                                   ObjectMapper objectMapper) {
        this.skillMapper = skillMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 技能列表：供复核页展示状态、别名数与合并去向（T052）。
     */
    public List<cn.njuit.data.persistence.SkillRow> list(String status, String keyword) {
        String normalizedStatus = (status == null || status.trim().isEmpty()) ? null : status.trim();
        String normalizedKeyword = (keyword == null || keyword.trim().isEmpty()) ? null : keyword.trim();
        return skillMapper.findAll(normalizedStatus, normalizedKeyword);
    }

    /**
     * 修正技能标准名，留存历史值与修正人，并标记受影响统计需重算（AC-10）。
     */
    @Transactional
    public SkillChangeResult rename(long skillId, String newName, long operatorId) {
        SkillRecord skill = require(skillId);
        String trimmed = newName == null ? "" : newName.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("新技能名不能为空");
        }
        SkillRecord existing = skillMapper.findByName(trimmed);
        if (existing != null && existing.getId() != skillId) {
            throw new IllegalArgumentException("技能名已存在：" + trimmed);
        }

        Map<String, Object> snapshot = new LinkedHashMap<String, Object>();
        snapshot.put("skill_name", skill.getSkillName());
        snapshot.put("status", skill.getStatus());
        snapshot.put("version_no", Integer.valueOf(skill.getVersionNo()));

        int newVersion = skill.getVersionNo() + 1;
        skillMapper.updateName(skillId, trimmed, newVersion);
        List<String> changed = new ArrayList<String>();
        changed.add("skill_name");
        recordVersion(skillId, newVersion - 1, "UPDATE", snapshot, changed, operatorId);
        return new SkillChangeResult(skillId, newVersion, true, false);
    }

    /**
     * 把 source 标签合并到 target：引用迁移、别名归并、状态标记与版本记录同事务（AC-11）。
     */
    @Transactional
    public SkillChangeResult merge(long sourceId, long targetId, long operatorId) {
        if (sourceId == targetId) {
            throw new IllegalArgumentException("不能把技能合并到自身（MERGE_SELF）");
        }
        SkillRecord source = require(sourceId);
        SkillRecord target = require(targetId);
        if ("MERGED".equals(source.getStatus())) {
            throw new IllegalArgumentException("源技能已合并（ALREADY_MERGED）");
        }
        ensureNoCycle(sourceId, target);

        Map<String, Object> snapshot = new LinkedHashMap<String, Object>();
        snapshot.put("skill_name", source.getSkillName());
        snapshot.put("status", source.getStatus());
        snapshot.put("merged_into_id", source.getMergedIntoId());
        snapshot.put("version_no", Integer.valueOf(source.getVersionNo()));

        int migrated = jdbcTemplate.update("UPDATE job_skill SET skill_id = ? WHERE skill_id = ?",
                Long.valueOf(targetId), Long.valueOf(sourceId));

        List<String> sourceAliases = skillMapper.findAliasNames(sourceId);
        for (String alias : sourceAliases) {
            skillMapper.insertAliasIgnore(targetId, alias, "SYNONYM", "MANUAL", operatorId);
        }
        skillMapper.deleteAliases(sourceId);
        skillMapper.insertAliasIgnore(targetId, source.getSkillName(), "SYNONYM", "MANUAL", operatorId);

        int newVersion = source.getVersionNo() + 1;
        skillMapper.markMerged(sourceId, targetId, newVersion);
        List<String> changed = new ArrayList<String>();
        changed.add("status");
        changed.add("merged_into_id");
        if (migrated > 0) {
            changed.add("job_skill.skill_id");
        }
        recordVersion(sourceId, source.getVersionNo(), "MERGE", snapshot, changed, operatorId);
        return new SkillChangeResult(sourceId, newVersion, true, true);
    }

    /**
     * 新增同义别名；同一技能下别名唯一。
     */
    @Transactional
    public long addAlias(long skillId, String aliasName, String aliasType, long operatorId) {
        require(skillId);
        String trimmed = aliasName == null ? "" : aliasName.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("别名不能为空");
        }
        if (skillMapper.countAlias(skillId, trimmed) > 0) {
            throw new IllegalArgumentException("别名已存在（ALIAS_EXISTS）：" + trimmed);
        }
        String type = aliasType == null || aliasType.trim().isEmpty() ? "SYNONYM" : aliasType.trim();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO skill_alias (skill_id, alias_name, alias_type, merge_source, operator_id)"
                            + " VALUES (?, ?, ?, 'MANUAL', ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, skillId);
            ps.setString(2, trimmed);
            ps.setString(3, type);
            ps.setLong(4, operatorId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("别名写入失败：未取得自增主键");
        }
        return key.longValue();
    }

    private SkillRecord require(long skillId) {
        SkillRecord record = skillMapper.findById(skillId);
        if (record == null) {
            throw new IllegalArgumentException("技能不存在：" + skillId);
        }
        return record;
    }

    /** 目标标签的合并链若回到源标签，则拒绝，避免形成环。 */
    private void ensureNoCycle(long sourceId, SkillRecord target) {
        Set<Long> visited = new HashSet<Long>();
        Long cursor = Long.valueOf(target.getId());
        int guard = 0;
        while (cursor != null && cursor.longValue() != 0L) {
            if (!visited.add(cursor)) {
                return;
            }
            if (cursor.longValue() == sourceId) {
                throw new IllegalArgumentException("合并会形成环（MERGE_CYCLE）");
            }
            if (++guard > 64) {
                throw new IllegalStateException("合并链过深，疑似数据异常");
            }
            SkillRecord current = skillMapper.findById(cursor.longValue());
            if (current == null) {
                return;
            }
            cursor = current.getMergedIntoId();
        }
    }

    private void recordVersion(long skillId, int versionNo, String changeType,
                               Map<String, Object> snapshot, List<String> changedFields, long operatorId) {
        jdbcTemplate.update("INSERT INTO record_version (entity_type, entity_id, version_no, snapshot,"
                        + " changed_fields, change_type, batch_id, operator_id)"
                        + " VALUES ('SKILL', ?, ?, ?, ?, ?, NULL, ?)",
                Long.valueOf(skillId), Integer.valueOf(versionNo), toJson(snapshot),
                toJson(changedFields), changeType, Long.valueOf(operatorId));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("版本快照序列化失败", ex);
        }
    }
}
