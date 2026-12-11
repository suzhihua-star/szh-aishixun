package cn.njuit.ai.application.forecast;

/**
 * 一次预测的训练评估：留出回测误差 + 参与训练的实体数。
 *
 * <p>MAPE/MAE/RMSE 存在 forecast_eval 表里，后续样本增加重跑即可对比同一模型是否变好
 * （REQ-09 持续评估优化）。
 */
public class ForecastEvaluationView {

    private String modelCode;
    private String modelLabel;
    private String evalMethod;
    private double mape;
    private double mae;
    private double rmse;
    private int holdout;
    private int entities;
    private String note;

    public String getModelCode() {
        return modelCode;
    }

    public void setModelCode(String modelCode) {
        this.modelCode = modelCode;
    }

    public String getModelLabel() {
        return modelLabel;
    }

    public void setModelLabel(String modelLabel) {
        this.modelLabel = modelLabel;
    }

    public String getEvalMethod() {
        return evalMethod;
    }

    public void setEvalMethod(String evalMethod) {
        this.evalMethod = evalMethod;
    }

    public double getMape() {
        return mape;
    }

    public void setMape(double mape) {
        this.mape = mape;
    }

    public double getMae() {
        return mae;
    }

    public void setMae(double mae) {
        this.mae = mae;
    }

    public double getRmse() {
        return rmse;
    }

    public void setRmse(double rmse) {
        this.rmse = rmse;
    }

    public int getHoldout() {
        return holdout;
    }

    public void setHoldout(int holdout) {
        this.holdout = holdout;
    }

    public int getEntities() {
        return entities;
    }

    public void setEntities(int entities) {
        this.entities = entities;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
