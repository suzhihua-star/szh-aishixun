package cn.njuit.curriculum.persistence;

/**
 * 知识点行（TABLE-22 knowledge_point）。
 *
 * <p>覆盖页、案例资源页与预测建议共用同一份知识点目录，因此把类型/阶段/难度一并读出，
 * 避免前端为了展示再拉一次字典。
 */
public class KnowledgePointRow {

    private Long id;
    private String kpCode;
    private String kpName;
    private String kpType;
    private String stage;
    private String difficulty;
    private String description;
    private String status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
