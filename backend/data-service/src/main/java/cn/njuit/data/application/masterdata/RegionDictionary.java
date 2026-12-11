package cn.njuit.data.application.masterdata;

import cn.njuit.data.application.dataset.ZhilianWorkbookReader;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 城市 → 省份解析：CSV 导入只带「工作城市」时补齐省份。
 *
 * <p>复用数据集导入的 {@code dataset/city-province.json}，避免前端再维护一份
 * 270 城市的映射；找不到时返回 {@code null}，由导入校验给出「省市不完整」。</p>
 */
@Service
public class RegionDictionary {

    private final Map<String, String> cityProvince;

    public RegionDictionary() {
        this.cityProvince = ZhilianWorkbookReader.cityProvince();
    }

    /**
     * 按城市名找省份；兼容「北京 / 北京市」「五家渠 / 五家渠市」两种写法。
     */
    public String provinceOf(String city) {
        if (city == null || city.trim().isEmpty()) {
            return null;
        }
        String value = city.trim();
        String province = cityProvince.get(value);
        if (province != null) {
            return province;
        }
        if (value.endsWith("市")) {
            province = cityProvince.get(value.substring(0, value.length() - 1));
            if (province != null) {
                return province;
            }
        } else {
            province = cityProvince.get(value + "市");
            if (province != null) {
                return province;
            }
        }
        return null;
    }
}
