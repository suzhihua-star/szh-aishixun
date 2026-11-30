package cn.njuit.ai.domain.forecast;

/**
 * 预警：必须说明「谁、往哪变、变多少、凭什么」（spec AC-15）。
 *
 * <p>实现来源：T020。
 */
public final class Alert {

    private final AlertType type;
    private final AlertEntityType entityType;
    private final Long entityId;
    private final String regionCode;
    private final Direction direction;
    private final double magnitude;
    private final String thresholdJson;
    private final String basis;
    private final Long statSnapshotId;
    private final Long forecastResultId;

    Alert(AlertType type, AlertEntityType entityType, Long entityId, String regionCode,
          Direction direction, double magnitude, String thresholdJson, String basis,
          Long statSnapshotId, Long forecastResultId) {
        this.type = type;
        this.entityType = entityType;
        this.entityId = entityId;
        this.regionCode = regionCode;
        this.direction = direction;
        this.magnitude = magnitude;
        this.thresholdJson = thresholdJson;
        this.basis = basis;
        this.statSnapshotId = statSnapshotId;
        this.forecastResultId = forecastResultId;
    }

    public AlertType type() {
        return type;
    }

    public AlertEntityType entityType() {
        return entityType;
    }

    public Long entityId() {
        return entityId;
    }

    public String regionCode() {
        return regionCode;
    }

    public Direction direction() {
        return direction;
    }

    public double magnitude() {
        return magnitude;
    }

    public String thresholdJson() {
        return thresholdJson;
    }

    public String basis() {
        return basis;
    }

    public Long statSnapshotId() {
        return statSnapshotId;
    }

    public Long forecastResultId() {
        return forecastResultId;
    }
}
