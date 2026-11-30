package cn.njuit.common.domain;

/**
 * 置信度：模型或规则给出的可信程度，限定 [0,1]。
 *
 * <p>实现来源：T021 / spec.md REQ-03（置信度与复核状态）。
 */
public final class Confidence {

    private final double value;

    private Confidence(double value) {
        this.value = value;
    }

    public static Confidence of(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException("置信度必须是有限数值，实际 " + value);
        }
        if (value < 0 || value > 1) {
            throw new IllegalArgumentException("置信度必须在 [0,1]，实际 " + value);
        }
        return new Confidence(value);
    }

    public double value() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Confidence && Double.compare(((Confidence) o).value, value) == 0;
    }

    @Override
    public int hashCode() {
        return Double.hashCode(value);
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }
}
