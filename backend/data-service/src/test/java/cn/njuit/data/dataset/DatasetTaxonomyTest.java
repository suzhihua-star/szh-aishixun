package cn.njuit.data.dataset;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.njuit.data.application.dataset.DatasetTaxonomy;
import org.junit.jupiter.api.Test;

/** 数据集字段归一规则（T076/T078）：HTML 清洗、枚举映射与经验区间。 */
class DatasetTaxonomyTest {

    @Test
    void cleanTextRemovesTagsAndEntities() {
        String cleaned = DatasetTaxonomy.cleanText(
                "<div>负责&nbsp;<b>Java</b> 开发&mdash;联调</div><p>熟悉&nbsp;Spring</p>");

        assertTrue(cleaned.contains("负责"));
        assertTrue(cleaned.contains("Java"));
        assertTrue(cleaned.contains("Spring"));
        assertTrue(cleaned.indexOf('<') < 0, "标签应被清掉");
        assertTrue(cleaned.indexOf("&nbsp;") < 0, "实体应被替换");
    }

    @Test
    void cleanTextReturnsNullForBlank() {
        assertNull(DatasetTaxonomy.cleanText(null));
        assertNull(DatasetTaxonomy.cleanText("  <p> </p> "));
    }

    @Test
    void cleanTextRemovesDoubleEncodedAndDanglingTags() {
        String cleaned = DatasetTaxonomy.cleanText("职位福利：五险一金 &lt;div&gt; 年终奖 </div");

        assertEquals("职位福利：五险一金 年终奖", cleaned);
        assertTrue(cleaned.indexOf('<') < 0, "实体解码后出现的标签也要清掉");
    }

    @Test
    void educationMapsToEnum() {
        assertEquals("BACHELOR", DatasetTaxonomy.education("本科"));
        assertEquals("COLLEGE", DatasetTaxonomy.education("大专"));
        assertEquals("SECONDARY", DatasetTaxonomy.education("中专"));
        assertEquals("MASTER", DatasetTaxonomy.education("硕士"));
        assertEquals("DOCTOR", DatasetTaxonomy.education("博士"));
        assertEquals("UNLIMITED", DatasetTaxonomy.education("学历不限"));
        assertEquals("UNLIMITED", DatasetTaxonomy.education(null));
    }

    @Test
    void postingTypeMapsToEnum() {
        assertEquals("FULL_TIME", DatasetTaxonomy.postingType("全职"));
        assertEquals("INTERNSHIP", DatasetTaxonomy.postingType("实习"));
        assertEquals("PART_TIME", DatasetTaxonomy.postingType("兼职/临时"));
        assertEquals("CAMPUS", DatasetTaxonomy.postingType("校园"));
        assertEquals("OTHER", DatasetTaxonomy.postingType(null));
    }

    @Test
    void experienceParsesRanges() {
        assertArrayEquals(new Integer[] {Integer.valueOf(1), Integer.valueOf(3)},
                DatasetTaxonomy.experience("1-3年"));
        assertArrayEquals(new Integer[] {Integer.valueOf(5), Integer.valueOf(10)},
                DatasetTaxonomy.experience("5-10年"));
        assertArrayEquals(new Integer[] {Integer.valueOf(10), null},
                DatasetTaxonomy.experience("10年以上"));
        assertArrayEquals(new Integer[] {null, Integer.valueOf(1)},
                DatasetTaxonomy.experience("1年以下"));
        assertArrayEquals(new Integer[] {Integer.valueOf(0), Integer.valueOf(0)},
                DatasetTaxonomy.experience("无经验"));
        assertArrayEquals(new Integer[] {null, null}, DatasetTaxonomy.experience("不限"));
    }
}
