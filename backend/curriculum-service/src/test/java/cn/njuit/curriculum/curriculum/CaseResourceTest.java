package cn.njuit.curriculum.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.njuit.common.web.ErrorCode;
import cn.njuit.curriculum.CurriculumServiceApplication;
import cn.njuit.curriculum.application.curriculum.CaseResourceService;
import cn.njuit.curriculum.application.curriculum.CaseUpload;
import cn.njuit.curriculum.application.curriculum.CaseView;
import cn.njuit.curriculum.application.curriculum.FileTooLargeException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
 * AC-19：案例上传、关联知识点、按技能点/课程检索与版本查询。
 *
 * <p>实现来源：T037。
 */
@Testcontainers
@SpringBootTest(classes = CurriculumServiceApplication.class)
class CaseResourceTest {

    private static final String MYSQL_IMAGE = "docker.m.daocloud.io/library/mysql:8.0.36";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse(MYSQL_IMAGE).asCompatibleSubstituteFor("mysql"))
            .withDatabaseName("curriculum_db")
            .withUsername("test")
            .withPassword("test");

    @TempDir
    static Path storageRoot;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.locations", () -> "filesystem:src/main/resources/db/migration");
        registry.add("app.storage.root", () -> storageRoot.toString());
    }

    @Autowired
    private CaseResourceService service;

    @Autowired
    private JdbcTemplate jdbc;

    private long kpJava;
    private long kpTest;
    private long courseId;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM case_resource_kp");
        jdbc.update("DELETE FROM case_resource");
        jdbc.update("DELETE FROM skill_kp");
        jdbc.update("DELETE FROM course_kp");
        jdbc.update("DELETE FROM knowledge_point");
        jdbc.update("DELETE FROM course");

        jdbc.update("INSERT INTO knowledge_point (kp_code, kp_name, kp_type) VALUES ('KP-JAVA','Java 编程','SKILL'),"
                + " ('KP-TEST','单元测试','SKILL')");
        kpJava = kpId("KP-JAVA");
        kpTest = kpId("KP-TEST");

        jdbc.update("INSERT INTO course (course_code, course_name) VALUES ('SE-201','软件测试')");
        courseId = jdbc.queryForObject("SELECT id FROM course WHERE course_code='SE-201'", Long.class);
        jdbc.update("INSERT INTO course_kp (course_id, kp_id, coverage_level) VALUES (?, ?, 'FULL')", courseId, kpTest);
    }

    private long kpId(String code) {
        return jdbc.queryForObject("SELECT id FROM knowledge_point WHERE kp_code = ?", Long.class, code);
    }

    private CaseUpload upload(String code, String content, Long... kpIds) {
        return new CaseUpload(code, "示例案例", "CASE", "演示", content.getBytes(StandardCharsets.UTF_8),
                "case.txt", Arrays.asList(kpIds), 7L);
    }

    @Test
    void uploadPersistsFileAndSearchableByKnowledgePoint() throws Exception {
        CaseView view = service.upload(upload("CASE-001", "hello", kpJava));

        assertEquals("CASE-001", view.getResourceCode());
        assertEquals(Integer.valueOf(1), view.getVersionNo());
        assertEquals(1, view.getKpIds().size());
        assertTrue(Files.exists(Paths.get(view.getStoragePath())), "文件必须落本地卷");

        List<CaseView> byKp = service.search(kpJava, null);
        assertEquals(1, byKp.size());
        assertEquals("CASE-001", byKp.get(0).getResourceCode());
    }

    @Test
    void duplicateSameContentIsIdempotent() {
        CaseView first = service.upload(upload("CASE-002", "same", kpJava));
        CaseView second = service.upload(upload("CASE-002", "same", kpJava));

        assertEquals(first.getId(), second.getId(), "同内容重复上传返回既有资源");
        assertEquals(Integer.valueOf(1), second.getVersionNo());
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM case_resource WHERE resource_code='CASE-002'", Integer.class));
    }

    @Test
    void changedContentIncrementsVersionAndKeepsOldFile() {
        CaseView v1 = service.upload(upload("CASE-003", "v1", kpJava));
        CaseView v2 = service.upload(upload("CASE-003", "v2", kpJava));

        assertEquals(Integer.valueOf(2), v2.getVersionNo());
        assertNotEquals(v1.getFileHash(), v2.getFileHash());
        assertTrue(Files.exists(Paths.get(v1.getStoragePath())), "旧版本文件必须保留");
        assertTrue(Files.exists(Paths.get(v2.getStoragePath())));
    }

    @Test
    void searchByCourseFindsResourcesLinkedToCoveredKnowledgePoints() {
        service.upload(upload("CASE-004", "coverage", kpTest));

        List<CaseView> byCourse = service.search(null, courseId);

        assertEquals(1, byCourse.size());
        assertEquals("CASE-004", byCourse.get(0).getResourceCode());
    }

    @Test
    void oversizeFileIsRejected() {
        byte[] big = new byte[6 * 1024 * 1024];
        CaseUpload upload = new CaseUpload("CASE-005", "大文件", "CASE", null, big, "big.bin",
                Arrays.asList(kpJava), 7L);

        FileTooLargeException ex = null;
        try {
            service.upload(upload);
        } catch (FileTooLargeException e) {
            ex = e;
        }
        assertTrue(ex != null, "超限必须拒绝");
        assertEquals(ErrorCode.FILE_TOO_LARGE, ex.errorCode());
        assertEquals(413, ex.errorCode().httpStatus());
    }
}
