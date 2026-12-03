package cn.njuit.data.dataset;

import static org.assertj.core.api.Assertions.assertThat;

import cn.njuit.data.DataServiceApplication;
import cn.njuit.data.application.dataset.DatasetImportResult;
import cn.njuit.data.application.dataset.DatasetImportService;
import java.io.ByteArrayOutputStream;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * AC-27：智联数据集整包入库与字段归一（T077 验收）。
 *
 * <p>用 3 行 mini xlsx 覆盖：HTML 清洗、学历/经验枚举、同键覆盖不新增行、
 * 重复文件按指纹幂等返回既有批次（INV-08）。全量 13,464 行的验收记录在
 * `logs/verify3.sql` 与提交说明中。</p>
 *
 * <p>实现来源：T076–T078。</p>
 */
@SpringBootTest(classes = DataServiceApplication.class)
@Testcontainers
class DatasetImportTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("data_db")
            .withUsername("test")
            .withPassword("test");

    private static final String[] HEADERS = {
            "企业名称", "招聘岗位", "工作城市", "工作区域", "最低月薪", "最高月薪", "职位描述",
            "学历要求", "要求经验", "招聘人数", "招聘类别", "初级分类", "公司地点", "工作地点",
            "招聘发布日期", "招聘结束日期", "招聘发布年份", "招聘结束年份", "来源"
    };

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private DatasetImportService service;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seedSource() {
        jdbc.execute("DELETE FROM record_version");
        jdbc.execute("DELETE FROM job_posting");
        jdbc.execute("DELETE FROM job");
        jdbc.execute("DELETE FROM enterprise");
        jdbc.execute("DELETE FROM import_batch");
        jdbc.execute("DELETE FROM data_source");
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                        + " authorization_date, status, compliance_note) VALUES (?, ?, 'PLATFORM_PUBLIC', 1,"
                        + " CURDATE(), 'ACTIVE', ?)",
                "ZLTEST", "智联招聘（测试）", "仅用于单元测试");
    }

    @Test
    void importsWorkbookCleansFieldsAndOverwritesDuplicates() throws Exception {
        byte[] bytes = workbook();
        DatasetImportResult result = service.importWorkbook(bytes, "ZLTEST", 7L, true);

        assertThat(result.getRowsRead()).isEqualTo(3);
        assertThat(result.getStatus()).isEqualTo("IMPORTED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM job_posting", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM enterprise", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM record_version", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM job WHERE description LIKE '%<%'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT education FROM job_posting ORDER BY id ASC LIMIT 1", String.class))
                .isEqualTo("BACHELOR");
        assertThat(jdbc.queryForObject(
                "SELECT experience_min FROM job_posting ORDER BY id ASC LIMIT 1", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT experience_max FROM job_posting ORDER BY id ASC LIMIT 1", Integer.class))
                .isEqualTo(3);
    }

    @Test
    void repeatedUploadReturnsExistingBatch() throws Exception {
        byte[] bytes = workbook();
        DatasetImportResult first = service.importWorkbook(bytes, "ZLTEST", 7L, false);
        DatasetImportResult second = service.importWorkbook(bytes, "ZLTEST", 7L, false);

        assertThat(second.getBatchId()).isEqualTo(first.getBatchId());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batch", Integer.class)).isEqualTo(1);
    }

    private byte[] workbook() throws Exception {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = book.createSheet("智联招聘数据库2024");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            writeRow(sheet.createRow(1), "京北方信息技术股份有限公司", "Java开发工程师", "北京",
                    "8000", "12000", "<div>负责 Java 服务开发</div>", "本科", "1-3年", "全职", "2024-05-11");
            writeRow(sheet.createRow(2), "合肥泰盈信息科技有限公司", "软件测试工程师", "合肥",
                    "6000", "9000", "<p>负责测试用例设计</p>", "大专", "3-5年", "全职", "2024-04-18");
            // 与第 1 行同键（企业+岗位+城市+日期），应按覆盖处理，不新增招聘需求
            writeRow(sheet.createRow(3), "京北方信息技术股份有限公司", "Java开发工程师", "北京",
                    "9000", "13000", "<div>负责 Java 服务开发与联调</div>", "本科", "1-3年", "全职", "2024-05-11");
            book.write(out);
            return out.toByteArray();
        }
    }

    private void writeRow(Row row, String enterprise, String job, String city, String salaryMin,
                          String salaryMax, String description, String education, String experience,
                          String postingType, String publishDate) {
        row.createCell(0).setCellValue(enterprise);
        row.createCell(1).setCellValue(job);
        row.createCell(2).setCellValue(city);
        row.createCell(4).setCellValue(salaryMin);
        row.createCell(5).setCellValue(salaryMax);
        row.createCell(6).setCellValue(description);
        row.createCell(7).setCellValue(education);
        row.createCell(8).setCellValue(experience);
        row.createCell(10).setCellValue(postingType);
        row.createCell(14).setCellValue(publishDate);
        row.createCell(18).setCellValue("智联招聘");
    }
}
