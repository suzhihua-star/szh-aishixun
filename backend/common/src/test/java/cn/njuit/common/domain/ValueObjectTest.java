package cn.njuit.common.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Implements: [AC-12][T020]
 */
class ValueObjectTest {

    @Test
    @DisplayName("区域编码规范化并可用作稳定键")
    void regionCodeNormalizes() {
        RegionCode code = RegionCode.of(" 江苏 ", "南京");

        assertEquals("江苏", code.province());
        assertEquals("江苏/南京", code.key());
        assertEquals(code, RegionCode.of("江苏", " 南京 "));
    }

    @Test
    @DisplayName("非法区域码在构造时拒绝")
    void rejectsIllegalRegionCode() {
        assertThrows(IllegalArgumentException.class, () -> RegionCode.of(" ", "南京"));
        assertThrows(IllegalArgumentException.class, () -> RegionCode.of("江苏", null));
        assertThrows(IllegalArgumentException.class,
                () -> RegionCode.of("江苏", "这是一个明显超过三十二个字符上限的城市名称用于测试长度校验是否生效"));
    }

    @Test
    @DisplayName("学年以起始年表示，标签为两年跨度")
    void academicYearFormatsSpan() {
        AcademicYear year = AcademicYear.of(2024);

        assertEquals(2024, year.startYear());
        assertEquals(2025, year.endYear());
        assertEquals("2024-2025", year.label());
        assertEquals(2025, year.next().startYear());
    }

    @Test
    @DisplayName("学年超出合理区间时拒绝")
    void rejectsIllegalAcademicYear() {
        assertThrows(IllegalArgumentException.class, () -> AcademicYear.of(1999));
        assertThrows(IllegalArgumentException.class, () -> AcademicYear.of(2101));
    }

    @Test
    @DisplayName("置信度限定在 [0,1] 且拒绝 NaN")
    void confidenceBounds() {
        assertEquals(1.0, Confidence.of(1).value(), 1e-9);
        assertEquals(0.0, Confidence.of(0).value(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> Confidence.of(-0.1));
        assertThrows(IllegalArgumentException.class, () -> Confidence.of(1.1));
        assertThrows(IllegalArgumentException.class, () -> Confidence.of(Double.NaN));
    }

    @Test
    @DisplayName("区域目录覆盖长三角四地，未收录区域返回 false")
    void regionCatalogCoversYangtzeDelta() {
        RegionCatalog catalog = RegionCatalog.defaultCatalog();

        assertEquals(4, catalog.provinces().size());
        assertTrue(catalog.contains(RegionCode.of("江苏", "南京")));
        assertTrue(catalog.contains(RegionCode.of("浙江", "杭州")));
        assertTrue(catalog.contains(RegionCode.of("上海", "上海")));
        assertTrue(catalog.contains(RegionCode.of("安徽", "合肥")));
        assertFalse(catalog.contains(RegionCode.of("北京", "北京")));
        assertEquals(13, catalog.cities("江苏").size());
        assertEquals(11, catalog.cities("浙江").size());
        assertEquals(16, catalog.cities("安徽").size());
    }
}
