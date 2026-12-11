package cn.njuit.data.ingest;

import cn.njuit.data.application.ingest.ImportRow;
import cn.njuit.data.application.masterdata.RegionDictionary;
import cn.njuit.data.interfaces.web.dto.ImportRowRequest;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** CSV 19 列表头 → ImportRow 的字段归一与省份补齐（T023 / AC-09）。 */
class CsvImportMappingTest {

    @Test
    void mapsEducationExperienceAndPostingType() {
        ImportRowRequest request = new ImportRowRequest();
        request.setRowNo(1);
        request.setEnterpriseName("示例科技");
        request.setJobName("Java开发工程师");
        request.setCity("南京");
        request.setPublishDate(LocalDate.of(2024, 6, 13));
        request.setDescription("<p>负责后端服务开发&nbsp;与维护</p>");
        request.setSalaryMin(9000);
        request.setSalaryMax(14000);
        request.setEducationRaw("本科");
        request.setExperienceRaw("1-3年");
        request.setPostingType("全职");
        request.setJobCategory("后端开发");

        ImportRow row = request.toDomain();

        assertEquals("BACHELOR", row.education());
        assertEquals("本科", row.educationRaw());
        assertEquals("1-3年", row.experienceRaw());
        assertEquals(Integer.valueOf(1), row.experienceMin());
        assertEquals(Integer.valueOf(3), row.experienceMax());
        assertEquals("FULL_TIME", row.postingType());
        assertEquals("后端开发", row.jobCategory());
        assertEquals("负责后端服务开发 与维护", row.description());
    }

    @Test
    void resolvesProvinceFromCityForCsvRows() {
        RegionDictionary dictionary = new RegionDictionary();

        assertEquals("江苏省", dictionary.provinceOf("南京"));
        assertEquals("江苏省", dictionary.provinceOf("南京市"));
        assertEquals("北京市", dictionary.provinceOf("北京"));
        assertEquals("上海市", dictionary.provinceOf("上海市"));
        assertNull(dictionary.provinceOf("不存在的地名"));
    }

    @Test
    void withProvinceOnlyReplacesProvince() {
        ImportRow original = new ImportRow(1, "示例科技", "Java开发", null, "南京",
                LocalDate.of(2024, 6, 13), "描述", 9000, 14000);

        ImportRow patched = original.withProvince("江苏省");

        assertEquals("江苏省", patched.province());
        assertEquals("南京", patched.city());
        assertEquals("示例科技", patched.enterpriseName());
        assertNull(original.province());
    }
}
