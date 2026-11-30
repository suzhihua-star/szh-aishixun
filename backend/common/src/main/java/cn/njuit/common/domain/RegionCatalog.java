package cn.njuit.common.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 长三角区域目录：省 → 市，作为区域维度的校验与展示来源。
 *
 * <p>实现来源：T021 / spec.md §5（区域维度可配置，首期覆盖江苏、浙江、安徽、上海）。
 * 数据来源为公开行政区划，变更时同步 region_dict（TABLE-38）。
 */
public final class RegionCatalog {

    private static final RegionCatalog DEFAULT = new RegionCatalog();

    private final Map<String, List<String>> provinces = new LinkedHashMap<>();

    private RegionCatalog() {
        provinces.put("江苏", Arrays.asList(
                "南京", "无锡", "徐州", "常州", "苏州", "南通", "连云港",
                "淮安", "盐城", "扬州", "镇江", "泰州", "宿迁"));
        provinces.put("浙江", Arrays.asList(
                "杭州", "宁波", "温州", "嘉兴", "湖州", "绍兴", "金华",
                "衢州", "舟山", "台州", "丽水"));
        provinces.put("安徽", Arrays.asList(
                "合肥", "芜湖", "蚌埠", "淮南", "马鞍山", "淮北", "铜陵", "安庆",
                "黄山", "滁州", "阜阳", "宿州", "六安", "亳州", "池州", "宣城"));
        provinces.put("上海", Collections.singletonList("上海"));
    }

    public static RegionCatalog defaultCatalog() {
        return DEFAULT;
    }

    public Set<String> provinces() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(provinces.keySet()));
    }

    public List<String> cities(String province) {
        List<String> cities = provinces.get(province);
        return cities == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(cities));
    }

    public boolean contains(RegionCode code) {
        return code != null && provinces.containsKey(code.province())
                && provinces.get(code.province()).contains(code.city());
    }

    @Override
    public String toString() {
        return "RegionCatalog" + provinces.keySet();
    }
}
