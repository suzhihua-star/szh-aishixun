package cn.njuit.curriculum.curriculum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.njuit.curriculum.CurriculumServiceApplication;
import cn.njuit.curriculum.application.curriculum.CourseCoverageView;
import cn.njuit.curriculum.application.curriculum.CourseService;
import cn.njuit.curriculum.application.curriculum.CreateKnowledgePointCommand;
import cn.njuit.curriculum.application.curriculum.DuplicateKnowledgePointException;
import cn.njuit.curriculum.application.curriculum.KnowledgePointService;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * AC-29：有权限的角色可自由新增知识点，并立即联动课程覆盖与技能映射。
 */
@Testcontainers
@SpringBootTest(classes = CurriculumServiceApplication.class)
@AutoConfigureMockMvc
class KnowledgePointAdminTest {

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
    private MockMvc mvc;

    @Autowired
    private KnowledgePointService service;

    @Autowired
    private CourseService courseService;

    @Autowired
    private JdbcTemplate jdbc;

    private long courseId;
    private long baseKpId;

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
        jdbc.update("INSERT INTO knowledge_point (kp_code, kp_name, kp_type, stage, difficulty)"
                + " VALUES ('KP-BASE','基础知识点','KNOWLEDGE','CODING','BASIC')");
        baseKpId = jdbc.queryForObject(
                "SELECT id FROM knowledge_point WHERE kp_code='KP-BASE'", Long.class);
        jdbc.update("INSERT INTO skill_kp (skill_id, kp_id, mapping_source) VALUES (101, ?, 'MANUAL')",
                baseKpId);
    }

    @Test
    void ac29TeacherCreatesKnowledgePointAndCourseCoverageSeesIt() throws Exception {
        mvc.perform(post("/api/v1/knowledge-points")
                        .header("X-User-Roles", "TEACHER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kpCode\":\"KP-REACT\",\"kpName\":\"React 组件化\","
                                + "\"kpType\":\"SKILL\",\"stage\":\"CODING\",\"difficulty\":\"INTERMEDIATE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpCode").value("KP-REACT"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mvc.perform(get("/api/v1/knowledge-points"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[1].kpCode").value("KP-REACT"));

        long kpId = jdbc.queryForObject(
                "SELECT id FROM knowledge_point WHERE kp_code='KP-REACT'", Long.class);
        courseService.addKnowledgePoints(courseId, kpAdd(kpId), 1L);
        CourseCoverageView coverage = courseService.coverage(courseId);
        assertEquals(1, coverage.getCovered().size());
        assertEquals("KP-REACT", coverage.getCovered().get(0).getKpCode());
    }

    @Test
    void ac29AuditorCannotCreateKnowledgePoint() throws Exception {
        mvc.perform(post("/api/v1/knowledge-points")
                        .header("X-User-Roles", "AUDITOR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kpCode\":\"KP-X\",\"kpName\":\"越权新增\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(2003));
    }

    @Test
    void ac29DuplicateCodeIsRejected() throws Exception {
        CreateKnowledgePointCommand command = new CreateKnowledgePointCommand();
        command.setKpCode("KP-BASE");
        command.setKpName("重复编码");
        boolean rejected = false;
        try {
            service.create(command);
        } catch (DuplicateKnowledgePointException ex) {
            rejected = true;
        }
        assertTrue(rejected);

        mvc.perform(post("/api/v1/knowledge-points")
                        .header("X-User-Roles", "SYSTEM_ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kpCode\":\"KP-BASE\",\"kpName\":\"重复编码\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(3003));
    }

    @Test
    void ac29InvalidTypeIsRejected() throws Exception {
        mvc.perform(post("/api/v1/knowledge-points")
                        .header("X-User-Roles", "TEACHER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kpCode\":\"KP-BAD\",\"kpName\":\"非法类型\",\"kpType\":\"ALIEN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void ac29CreateCanCarryInitialSkillLinks() throws Exception {
        mvc.perform(post("/api/v1/knowledge-points")
                        .header("X-User-Roles", "MAJOR_LEAD")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kpCode\":\"KP-LINK\",\"kpName\":\"带技能的知识点\","
                                + "\"skillIds\":[101]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skillIds[0]").value(101));
    }

    @Test
    void ac29SkillMappingCanBeAddedAndRemoved() throws Exception {
        mvc.perform(post("/api/v1/mappings/skill-kp")
                        .header("X-User-Roles", "TEACHER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillId\":202,\"kpId\":" + baseKpId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skillId").value(202));

        mvc.perform(delete("/api/v1/mappings/skill-kp")
                        .header("X-User-Roles", "TEACHER")
                        .param("skillId", "202")
                        .param("kpId", String.valueOf(baseKpId)))
                .andExpect(status().isNoContent());

        Integer remaining = jdbc.queryForObject(
                "SELECT COUNT(*) FROM skill_kp WHERE skill_id=202 AND kp_id=?",
                Integer.class, baseKpId);
        assertEquals(0, remaining);
    }

    @Test
    void ac29MappingToUnknownKnowledgePointIs404() throws Exception {
        mvc.perform(post("/api/v1/mappings/skill-kp")
                        .header("X-User-Roles", "TEACHER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillId\":101,\"kpId\":999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(3001));
    }

    private static cn.njuit.curriculum.application.curriculum.CourseKpAddCommand kpAdd(long kpId) {
        cn.njuit.curriculum.application.curriculum.CourseKpAddCommand command =
                new cn.njuit.curriculum.application.curriculum.CourseKpAddCommand();
        command.setKpIds(Collections.singletonList(kpId));
        return command;
    }
}
