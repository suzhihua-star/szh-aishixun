package cn.njuit.common.domain;

import java.util.Objects;

/**
 * 区域值对象：省 + 市，作为统计与预测的区域维度键。
 *
 * <p>实现来源：T002 / spec.md REQ-05（区域维度可配置）、db-design TABLE-38（region_dict）。
 */
public final class RegionCode {

    private static final int MAX_LENGTH = 32;

    private final String province;
    private final String city;

    private RegionCode(String province, String city) {
        this.province = province;
        this.city = city;
    }

    public static RegionCode of(String province, String city) {
        return new RegionCode(normalize(province, "province"), normalize(city, "city"));
    }

    private static String normalize(String value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " 不能为空白");
        }
        if (trimmed.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(field + " 长度不能超过 " + MAX_LENGTH);
        }
        return trimmed;
    }

    public String province() {
        return province;
    }

    public String city() {
        return city;
    }

    /** 返回 {@code 省/市} 形式的稳定键。 */
    public String key() {
        return province + "/" + city;
    }

    @Override
    public String toString() {
        return key();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RegionCode)) {
            return false;
        }
        RegionCode that = (RegionCode) o;
        return province.equals(that.province) && city.equals(that.city);
    }

    @Override
    public int hashCode() {
        return Objects.hash(province, city);
    }
}
