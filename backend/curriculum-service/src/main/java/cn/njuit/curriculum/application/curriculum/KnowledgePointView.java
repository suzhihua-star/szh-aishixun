package cn.njuit.curriculum.application.curriculum;

import java.util.List;

/**
 * 知识点视图（AC-29）：目录页、覆盖页与案例资源页共用。
 *
 * <p>skillIds 只带逻辑引用，技能名称由前端用 /api/v1/skills 目录补齐。
 */
public class KnowledgePointView {

    private final Long id;
    private final String kpCode;
    private final String kpName;
    private final String kpType;
    private final String stage;
    private final String difficulty;
    private final String description;
    private final String status;
    private final List<Long> skillIds;

    public KnowledgePointView(Long id, String kpCode, String kpName, String kpType, String stage,
            String difficulty, String description, String status, List<Long> skillIds) {
        this.id = id;
        this.kpCode = kpCode;
        this.kpName = kpName;
        this.kpType = kpType;
        this.stage = stage;
        this.difficulty = difficulty;
        this.description = description;
        this.status = status;
        this.skillIds = skillIds;
    }

    public Long getId() {
        return id;
    }

    public String getKpCode() {
        return kpCode;
    }

    public String getKpName() {
        return kpName;
    }

    public String getKpType() {
        return kpType;
    }

    public String getStage() {
        return stage;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public String getDescription() {
        return description;
    }

    public String getStatus() {
        return status;
    }

    public List<Long> getSkillIds() {
        return skillIds;
    }
}
