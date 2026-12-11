package cn.njuit.curriculum.application.curriculum;

import cn.njuit.curriculum.persistence.KnowledgePointMapper;
import cn.njuit.curriculum.persistence.KnowledgePointRow;
import cn.njuit.curriculum.persistence.SkillKpLinkRow;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 知识点目录维护（AC-29）。
 *
 * <p>新增知识点后必须立刻能被三处读到：课程覆盖页的「补充知识点」、案例资源上传的
 * 知识点选择、以及「技能—知识点」映射。三者共用 knowledge_point 与 skill_kp，
 * 所以这里不引入缓存，写后直接回读。
 */
@Service
public class KnowledgePointService {

    private static final Pattern KP_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9-]{1,31}$");
    private static final Set<String> KP_TYPES = new LinkedHashSet<String>(
            Arrays.asList("KNOWLEDGE", "SKILL", "TOOL", "ENGINEERING"));
    private static final Set<String> STAGES = new LinkedHashSet<String>(
            Arrays.asList("REQUIREMENT", "DESIGN", "CODING", "TESTING", "DEPLOY", "MAINTENANCE"));
    private static final Set<String> DIFFICULTIES = new LinkedHashSet<String>(
            Arrays.asList("BASIC", "INTERMEDIATE", "ADVANCED"));
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    private final KnowledgePointMapper mapper;

    public KnowledgePointService(KnowledgePointMapper mapper) {
        this.mapper = mapper;
    }

    public List<KnowledgePointView> list(String keyword) {
        List<KnowledgePointRow> rows = mapper.findAll(trimToNull(keyword));
        if (rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> ids = new ArrayList<Long>(rows.size());
        for (KnowledgePointRow row : rows) {
            ids.add(row.getId());
        }
        Map<Long, List<Long>> skillsByKp = new LinkedHashMap<Long, List<Long>>();
        for (SkillKpLinkRow link : mapper.findSkillLinksByKpIds(ids)) {
            List<Long> list = skillsByKp.get(link.getKpId());
            if (list == null) {
                list = new ArrayList<Long>();
                skillsByKp.put(link.getKpId(), list);
            }
            list.add(link.getSkillId());
        }
        List<KnowledgePointView> views = new ArrayList<KnowledgePointView>(rows.size());
        for (KnowledgePointRow row : rows) {
            List<Long> skillIds = skillsByKp.get(row.getId());
            views.add(toView(row, skillIds == null ? Collections.<Long>emptyList() : skillIds));
        }
        return views;
    }

    @Transactional
    public KnowledgePointView create(CreateKnowledgePointCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String code = trimToNull(command.getKpCode());
        if (code == null) {
            throw new IllegalArgumentException("知识点编码不能为空");
        }
        if (!KP_CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException("知识点编码需为 2-32 位字母、数字或短横线，且以字母或数字开头");
        }
        String name = trimToNull(command.getKpName());
        if (name == null) {
            throw new IllegalArgumentException("知识点名称不能为空");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("知识点名称不能超过 " + MAX_NAME_LENGTH + " 字");
        }
        String description = trimToNull(command.getDescription());
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("知识点说明不能超过 " + MAX_DESCRIPTION_LENGTH + " 字");
        }
        String type = normalize(command.getKpType(), "KNOWLEDGE", KP_TYPES, "知识点类型");
        String stage = normalize(command.getStage(), "CODING", STAGES, "软件工程阶段");
        String difficulty = normalize(command.getDifficulty(), "BASIC", DIFFICULTIES, "难度");
        if (mapper.findByCode(code) != null) {
            throw new DuplicateKnowledgePointException("知识点编码已存在：" + code);
        }
        KnowledgePointRow row = new KnowledgePointRow();
        row.setKpCode(code);
        row.setKpName(name);
        row.setKpType(type);
        row.setStage(stage);
        row.setDifficulty(difficulty);
        row.setDescription(description);
        row.setStatus("ACTIVE");
        mapper.insert(row);

        List<Long> skillIds = new ArrayList<Long>();
        for (Long skillId : new LinkedHashSet<Long>(safeSkills(command.getSkillIds()))) {
            if (skillId == null) {
                continue;
            }
            mapper.insertSkillKp(skillId, row.getId());
            skillIds.add(skillId);
        }
        return toView(row, skillIds);
    }

    @Transactional
    public SkillMappingView addSkillMapping(SkillMappingCommand command) {
        if (command == null || command.getSkillId() == null || command.getKpId() == null) {
            throw new IllegalArgumentException("skillId 与 kpId 均不能为空");
        }
        BigDecimal weight = command.getWeight();
        if (weight != null && (weight.compareTo(BigDecimal.ZERO) < 0
                || weight.compareTo(BigDecimal.ONE) > 0)) {
            throw new IllegalArgumentException("weight 需在 0-1 之间");
        }
        requireActiveKp(command.getKpId());
        mapper.insertSkillKp(command.getSkillId(), command.getKpId());
        return new SkillMappingView(command.getSkillId(), command.getKpId(), weight);
    }

    @Transactional
    public void removeSkillMapping(Long skillId, Long kpId) {
        if (skillId == null || kpId == null) {
            throw new IllegalArgumentException("skillId 与 kpId 均不能为空");
        }
        mapper.deleteSkillKp(skillId, kpId);
    }

    private void requireActiveKp(Long kpId) {
        KnowledgePointRow row = mapper.findById(kpId);
        if (row == null || !"ACTIVE".equals(row.getStatus())) {
            throw new NoSuchElementException("知识点不存在或已停用：" + kpId);
        }
    }

    private KnowledgePointView toView(KnowledgePointRow row, List<Long> skillIds) {
        return new KnowledgePointView(row.getId(), row.getKpCode(), row.getKpName(), row.getKpType(),
                row.getStage(), row.getDifficulty(), row.getDescription(), row.getStatus(), skillIds);
    }

    private static List<Long> safeSkills(List<Long> skillIds) {
        return skillIds == null ? Collections.<Long>emptyList() : skillIds;
    }

    private static String normalize(String value, String defaultValue, Set<String> allowed, String label) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            return defaultValue;
        }
        normalized = normalized.toUpperCase();
        if (!allowed.contains(normalized)) {
            throw new IllegalArgumentException(label + "取值不合法：" + value);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
