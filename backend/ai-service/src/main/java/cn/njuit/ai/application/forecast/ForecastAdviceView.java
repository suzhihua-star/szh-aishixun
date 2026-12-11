package cn.njuit.ai.application.forecast;

/**
 * 预测结果的决策建议：由预测值、增速与样本量按固定规则生成，使“建议”可被复核和追溯（INV-05）。
 * level 取值 good / info / warn，仅用于前端呈现语气，不参与统计口径。
 */
public class ForecastAdviceView {

    private String level;
    private String title;
    private String content;
    /** 依据：对象、预测值、增速、样本量或模型限制，便于用户回查。 */
    private String basis;

    public ForecastAdviceView() {
    }

    public ForecastAdviceView(String level, String title, String content, String basis) {
        this.level = level;
        this.title = title;
        this.content = content;
        this.basis = basis;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getBasis() {
        return basis;
    }

    public void setBasis(String basis) {
        this.basis = basis;
    }
}
