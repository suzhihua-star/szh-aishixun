package cn.njuit.ai.application.forecast;

/**
 * 预测模型目录项：告诉前端“有哪些模型、是否可用、需要多少样本”。
 *
 * <p>模型可用性由服务端判断，前端不再靠自由文本猜 modelCode/modelVersion。
 */
public class ForecastModelView {

    private Long id;
    private String modelCode;
    private String modelVersion;
    private String modelName;
    private String algorithm;
    private String provider;
    private String note;
    private boolean available;
    private int minSample;
    private String unavailableReason;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getModelCode() {
        return modelCode;
    }

    public void setModelCode(String modelCode) {
        this.modelCode = modelCode;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public int getMinSample() {
        return minSample;
    }

    public void setMinSample(int minSample) {
        this.minSample = minSample;
    }

    public String getUnavailableReason() {
        return unavailableReason;
    }

    public void setUnavailableReason(String unavailableReason) {
        this.unavailableReason = unavailableReason;
    }
}
