package cn.njuit.curriculum.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.njuit.curriculum.CurriculumServiceApplication;
import cn.njuit.curriculum.application.curriculum.CourseCoverageView;
import cn.njuit.curriculum.application.curriculum.CourseCreateCommand;
import cn.njuit.curriculum.application.curriculum.CourseKpAddCommand;
import cn.njuit.curriculum.application.curriculum.CourseService;
import cn.njuit.curriculum.application.curriculum.CoverageGap;
import cn.njuit.curriculum.application.curriculum.CoverageItem;
import cn.njuit.curriculum.application.curriculum.DuplicateCourseException;
import cn.njuit.curriculum.persistence.CourseRow;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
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
 * AC-17：查看某门课程时，显示覆盖知识点、对应岗位技能与未覆盖缺口（缺口显式标注）。
 *
 * <p>实现来源：T035。
 */
@Testcontainers
@SpringBootTest(classes = CurriculumServiceApplication.class)
class CoverageTest {

    private static final String MYSQL_IMAGE = "docker.m.daocloud.io/library/mysql:8.0.36";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse(MYSQL_IMAGE).asCompatibleSubstituteFor("mysql"))
            .withDatabaseName("curriculum_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.locations", () -> "filesystem:src/main/resources/db/migration");
    }

    @Autowired
    private CourseService courseService;

    @Autowired
    private JdbcTemplate jdbc;

    private long courseId;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM case_resource_kp");
        jdbc.update("DELETE FROM case_resource");
        jdbc.update("DELETE FROM skill_kp");
        jdbc.update("DELETE FROM course_kp");
        jdbc.update("DELETE FROM knowledge_point");
        jdbc.update("DELETE FROM course");

        jdbc.update("INSERT INTO course (course_code, course_name) VALUES ('SE-101','软件工程')");
        courseId = jdbc.queryForObject("SELECT id FROM course WHERE course_code='SE-101'", Long.class);

        jdbc.update("INSERT INTO knowledge_point (kp_code, kp_name, kp_type, stage) VALUES"
                + " ('KP-REQ','需求分析','KNOWLEDGE','REQUIREMENT'),"
                + " ('KP-TEST','单元测试','SKILL','TESTING'),"
                + " ('KP-DEPLOY','容器部署','TOOL','DEPLOY')");
        long req = kpId("KP-REQ");
        long test = kpId("KP-TEST");
        long deploy = kpId("KP-DEPLOY");

        jdbc.update("INSERT INTO course_kp (course_id, kp_id, coverage_level) VALUES (?, ?, 'FULL'), (?, ?, 'PARTIAL')",
                courseId, req, courseId, test);
        // 技能→知识点：需求分析、单元测试被课程覆盖；容器部署未覆盖，构成缺口。
        jdbc.update("INSERT INTO skill_kp (skill_id, kp_id) VALUES (101, ?), (102, ?), (103, ?)",
                req, test, deploy);
    }

    private long kpId(String code) {
        return jdbc.queryForObject("SELECT id FROM knowledge_point WHERE kp_code = ?", Long.class, code);
    }

    @Test
    void coverageListsKnowledgePointsAndMappedSkills() {
        CourseCoverageView view = courseService.coverage(courseId);

        assertEquals("软件工程", view.getCourseName());
        assertEquals(2, view.getCovered().size());
        List<String> codes = view.getCovered().stream().map(CoverageItem::getKpCode).collect(Collectors.toList());
        assertTrue(codes.contains("KP-REQ") && codes.contains("KP-TEST"));
        assertEquals(2, view.getSkillIds().size());
        assertTrue(view.getSkillIds().containsAll(Arrays.asList(101L, 102L)));
    }

    @Test
    void gapsAreExplicitlyMarked() {
        CourseCoverageView view = courseService.coverage(courseId);

        assertEquals(1, view.getGaps().size());
        CoverageGap gap = view.getGaps().get(0);
        assertEquals("KP-DEPLOY", gap.getKpCode());
        assertEquals(Arrays.asList(103L), gap.getSkillIds());
        assertTrue(gap.isExplicitGap(), "缺口必须显式标注（AC-17）");
    }

    @Test
    void unknownCourseIsRejected() {
        boolean thrown = false;
        try {
            courseService.coverage(99999L);
        } catch (IllegalArgumentException ex) {
            thrown = true;
        }
        assertTrue(thrown);
    }

    @Test
    void ac17CreatingCourseRegistersInitialKnowledgePoints() {
        CourseCreateCommand command = new CourseCreateCommand();
        command.setCourseCode("se-401");
        command.setCourseName("软件测试");
        command.setCredit(new java.math.BigDecimal("3.0"));
        command.setHours(48);
        command.setDescription("测试设计与自动化");
        command.setKpIds(Arrays.asList(kpId("KP-TEST"), kpId("KP-DEPLOY")));

        CourseRow created = courseService.create(command, 1L);

        assertEquals("SE-401", created.getCourseCode());
        assertEquals("软件测试", created.getCourseName());
        assertTrue(created.getId() > 0);
        CourseCoverageView view = courseService.coverage(created.getId());
        assertEquals(2, view.getCovered().size());
        List<String> codes = view.getCovered().stream().map(CoverageItem::getKpCode).collect(Collectors.toList());
        assertTrue(codes.contains("KP-TEST") && codes.contains("KP-DEPLOY"));
        assertEquals(2, view.getSkillIds().size());
        assertTrue(view.getSkillIds().containsAll(Arrays.asList(102L, 103L)));
    }

    @Test
    void ac17DuplicateCourseCodeIsRejected() {
        CourseCreateCommand command = new CourseCreateCommand();
        command.setCourseCode("se-101");
        command.setCourseName("重复课程");

        assertThrows(DuplicateCourseException.class, () -> courseService.create(command, 1L));
    }

    @Test
    void ac17InvalidCourseCodeIsRejected() {
        CourseCreateCommand command = new CourseCreateCommand();
        command.setCourseCode("401");
        command.setCourseName("非法课程号");

        assertThrows(IllegalArgumentException.class, () -> courseService.create(command, 1L));
    }

    @Test
    void ac17ExistingCourseCanAddKnowledgePointsIdempotently() {
        CourseKpAddCommand command = new CourseKpAddCommand();
        command.setKpIds(Arrays.asList(kpId("KP-DEPLOY"), kpId("KP-DEPLOY")));

        CourseCoverageView view = courseService.addKnowledgePoints(courseId, command, 1L);

        assertEquals(3, view.getCovered().size());
        assertTrue(view.getGaps().isEmpty());
        assertEquals(3, view.getSkillIds().size());
        CoverageItem deploy = view.getCovered().stream()
                .filter(item -> "KP-DEPLOY".equals(item.getKpCode()))
                .findFirst()
                .orElseThrow(AssertionError::new);
        assertEquals("PARTIAL", deploy.getCoverageLevel());

        CourseCoverageView again = courseService.addKnowledgePoints(courseId, command, 1L);
        assertEquals(3, again.getCovered().size());
        assertEquals(3, again.getSkillIds().size());
    }

    @Test
    void ac17AddingUnknownKnowledgePointIsRejectedWithoutPartialWrite() {
        CourseKpAddCommand command = new CourseKpAddCommand();
        command.setKpIds(Arrays.asList(kpId("KP-DEPLOY"), 999999L));

        assertThrows(IllegalArgumentException.class,
                () -> courseService.addKnowledgePoints(courseId, command, 1L));
        assertEquals(2, courseService.coverage(courseId).getCovered().size());
    }

    @Test
    void coverageDoesNotIncludeDisabledKnowledgePoints() {
        jdbc.update("UPDATE knowledge_point SET status='DISABLED' WHERE kp_code='KP-TEST'");

        CourseCoverageView view = courseService.coverage(courseId);

        assertEquals(1, view.getCovered().size());
        assertEquals("KP-REQ", view.getCovered().get(0).getKpCode());
        assertEquals(Arrays.asList(101L), view.getSkillIds());
        assertFalse(view.getSkillIds().contains(102L));
    }
}
