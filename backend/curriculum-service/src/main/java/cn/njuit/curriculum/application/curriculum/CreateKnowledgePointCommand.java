package cn.njuit.curriculum.application.curriculum;

import java.util.ArrayList;
import java.util.List;

/**
 * 新增知识点的输入（AC-29）。
 *
 * <p>编码与名称必填；类型、阶段、难度缺省为 KNOWLEDGE / CODING / BASIC，
 * 初始技能映射可选，创建后立即出现在覆盖页与案例资源页的选择器中。
 */
public class CreateKnowledgePointCommand {

    private String kpCode;
    private String kpName;
    private String kpType;
    private String stage;
    private String difficulty;
    private String description;
    private List<Long> skillIds = new ArrayList<Long>();

    public String getKpCode() {
        return kpCode;
    }

    public void setKpCode(String kpCode) {
        this.kpCode = kpCode;
    }

    public String getKpName() {
        return kpName;
    }

    public void setKpName(String kpName) {
        this.kpName = kpName;
    }

    public String getKpType() {
        return kpType;
    }

    public void setKpType(String kpType) {
        this.kpType = kpType;
    }

    public String getStage() {
        return stage;
    }

    public void setStage(String stage) {
        this.stage = stage;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<Long> getSkillIds() {
        return skillIds;
    }

    public void setSkillIds(List<Long> skillIds) {
        this.skillIds = skillIds == null ? new ArrayList<Long>() : skillIds;
    }
}
