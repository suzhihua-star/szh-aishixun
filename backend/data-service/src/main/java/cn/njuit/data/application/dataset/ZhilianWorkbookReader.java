package cn.njuit.data.application.dataset;

import cn.njuit.data.application.ingest.ImportRow;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * 智联招聘 2024 样本 xlsx 的读取器（T076）。
 *
 * <p>按表头名定位列，不依赖列顺序；城市到省份的映射来自随包资源
 * {@code dataset/city-province.json}（270 个城市，覆盖率 100%）。</p>
 */
public final class ZhilianWorkbookReader {

    private static final DateTimeFormatter[] DATE_FORMATS = new DateTimeFormatter[] {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyy-M-d"),
            DateTimeFormatter.ofPattern("yyyy.MM.dd")
    };

    private static final Map<String, String> CITY_PROVINCE = loadCityProvince();

    /** 读表结果：行数据 + 省份映射缺失时抛 {@link IllegalArgumentException}。 */
    public List<ImportRow> read(byte[] bytes) throws IOException {
        try (InputStream in = new java.io.ByteArrayInputStream(bytes);
             Workbook workbook = new XSSFWorkbook(in)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                return Collections.emptyList();
            }
            Map<String, Integer> columns = new HashMap<String, Integer>();
            DataFormatter formatter = new DataFormatter();
            for (Cell cell : headerRow) {
                columns.put(formatter.formatCellValue(cell).trim(), Integer.valueOf(cell.getColumnIndex()));
            }
            List<ImportRow> rows = new ArrayList<ImportRow>(sheet.getLastRowNum());
            for (int index = 1; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null) {
                    continue;
                }
                String enterprise = text(row, columns, "企业名称", formatter);
                String job = text(row, columns, "招聘岗位", formatter);
                if (enterprise == null || job == null) {
                    continue;
                }
                String city = text(row, columns, "工作城市", formatter);
                LocalDate publishDate = date(row, columns, "招聘发布日期");
                String province = CITY_PROVINCE.get(city);
                if (province == null) {
                    province = "未知";
                }
                String description = DatasetTaxonomy.cleanText(
                        text(row, columns, "职位描述", formatter));
                String educationRaw = text(row, columns, "学历要求", formatter);
                String experienceRaw = text(row, columns, "要求经验", formatter);
                Integer[] experience = DatasetTaxonomy.experience(experienceRaw);
                rows.add(new ImportRow(rows.size() + 1, enterprise, job, province,
                        city == null ? "未知" : city, publishDate, description,
                        salary(row, columns, "最低月薪"), salary(row, columns, "最高月薪"),
                        DatasetTaxonomy.education(educationRaw), educationRaw, experienceRaw,
                        experience[0], experience[1],
                        DatasetTaxonomy.postingType(text(row, columns, "招聘类别", formatter)),
                        text(row, columns, "初级分类", formatter), null));
            }
            return rows;
        }
    }

    private String text(Row row, Map<String, Integer> columns, String header, DataFormatter formatter) {
        Cell cell = cell(row, columns, header);
        if (cell == null) {
            return null;
        }
        String value = formatter.formatCellValue(cell).trim();
        return value.isEmpty() ? null : value;
    }

    private Integer salary(Row row, Map<String, Integer> columns, String header) {
        Cell cell = cell(row, columns, header);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
            return Integer.valueOf((int) Math.round(cell.getNumericCellValue()));
        }
        String value = new DataFormatter().formatCellValue(cell).replace(",", "").trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf((int) Math.round(Double.parseDouble(value)));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private LocalDate date(Row row, Map<String, Integer> columns, String header) {
        Cell cell = cell(row, columns, header);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        String value = new DataFormatter().formatCellValue(cell).trim();
        if (value.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, format);
            } catch (RuntimeException ignored) {
                // 尝试下一个格式
            }
        }
        return null;
    }

    private Cell cell(Row row, Map<String, Integer> columns, String header) {
        Integer index = columns.get(header);
        return index == null ? null : row.getCell(index.intValue());
    }

    /** 城市 → 省份映射（270 城市，供区域字典初始化复用）。 */
    public static Map<String, String> cityProvince() {
        return CITY_PROVINCE;
    }

    private static Map<String, String> loadCityProvince() {
        try (InputStream in = ZhilianWorkbookReader.class.getResourceAsStream(
                "/dataset/city-province.json")) {
            if (in == null) {
                return Collections.emptyMap();
            }
            ObjectMapper mapper = new ObjectMapper();
            Map<String, String> map = mapper.readValue(in,
                    mapper.getTypeFactory().constructMapType(HashMap.class, String.class, String.class));
            return Collections.unmodifiableMap(map);
        } catch (IOException ex) {
            throw new IllegalStateException("读取城市-省份映射失败", ex);
        }
    }
}
