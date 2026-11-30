package cn.njuit.data.masterdata;

import cn.njuit.data.application.masterdata.SkillChangeResult;
import cn.njuit.data.application.masterdata.SkillMaintenanceService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 技能修正、同义合并与引用迁移的集成测试（AC-10、AC-11）。
 *
 * <p>实现来源：T026。
 */
@SpringBootTest(classes = cn.njuit.data.DataServiceApplication.class)
@Testcontainers
class SkillMaintenanceTest {

    private static final DockerImageName MYSQL_IMAGE =
            DockerImageName.parse("docker.m.daocloud.io/library/mysql:8.0.36")
                    .asCompatibleSubstituteFor("mysql");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("data_db")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired
    private SkillMaintenanceService service;

    @Autowired
    private JdbcTemplate jdbc;

    private static final java.util.concurrent.atomic.AtomicInteger SEQ =
            new java.util.concurrent.atomic.AtomicInteger();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM record_version");
        jdbc.update("DELETE FROM skill_alias");
        jdbc.update("DELETE FROM job_skill");
        jdbc.update("DELETE FROM skill");
        jdbc.update("DELETE FROM job");
        jdbc.update("DELETE FROM enterprise");
        jdbc.update("DELETE FROM data_source");
    }

    @Test
    void renameRecordsHistoryOperatorAndRecalcTrigger() {
        long skillId = seedSkill("Java", "TECH");
        SkillChangeResult result = service.rename(skillId, "Java 开发", 99L);

        String current = jdbc.queryForObject("SELECT skill_name FROM skill WHERE id = ?", String.class, skillId);
        assertEquals("Java 开发", current);
        Integer versionNo = jdbc.queryForObject(
                "SELECT version_no FROM skill WHERE id = ?", Integer.class, skillId);
        assertEquals(Integer.valueOf(2), versionNo);
        assertTrue(result.recalcRequired(), "AC-10 要求修正后触发受影响统计重算");

        JsonNode snapshot = snapshotOf(skillId);
        assertEquals("Java", snapshot.path("skill_name").asText(), "历史值可查");
        Integer operator = jdbc.queryForObject(
                "SELECT operator_id FROM record_version WHERE entity_type = 'SKILL' AND entity_id = ?",
                Integer.class, skillId);
        assertEquals(Integer.valueOf(99), operator, "修正人可查");
    }

    @Test
    void mergeMigratesReferencesAndRecordsAlias() {
        long sourceId = seedSkill("Java编程", "TECH");
        long targetId = seedSkill("Java", "TECH");
        long jobId = seedJob();
        jdbc.update("INSERT INTO job_skill (job_id, skill_id, extract_source) VALUES (?, ?, 'MANUAL')",
                jobId, sourceId);

        SkillChangeResult result = service.merge(sourceId, targetId, 77L);

        Integer refs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM job_skill WHERE skill_id = ?", Integer.class, targetId);
        assertEquals(Integer.valueOf(1), refs, "岗位技能引用应统一到保留标签");
        Integer oldRefs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM job_skill WHERE skill_id = ?", Integer.class, sourceId);
        assertEquals(Integer.valueOf(0), oldRefs);

        String status = jdbc.queryForObject("SELECT status FROM skill WHERE id = ?", String.class, sourceId);
        assertEquals("MERGED", status);
        Long mergedInto = jdbc.queryForObject(
                "SELECT merged_into_id FROM skill WHERE id = ?", Long.class, sourceId);
        assertEquals(Long.valueOf(targetId), mergedInto);
        assertTrue(result.curriculumSyncRequired(), "AC-11 要求课程映射同步更新");

        Integer aliases = jdbc.queryForObject(
                "SELECT COUNT(*) FROM skill_alias WHERE skill_id = ? AND alias_name = 'Java编程'",
                Integer.class, targetId);
        assertEquals(Integer.valueOf(1), aliases, "被合并标签名应作为别名保留");
        assertEquals("MERGE", jdbc.queryForObject(
                "SELECT change_type FROM record_version WHERE entity_type = 'SKILL' AND entity_id = ?",
                String.class, sourceId));
    }

    @Test
    void mergeRejectsSelfAndReverseCycle() {
        long a = seedSkill("A", "TECH");
        long b = seedSkill("B", "TECH");
        assertThrows(IllegalArgumentException.class, () -> service.merge(a, a, 1L));
        service.merge(a, b, 1L);
        assertThrows(IllegalArgumentException.class, () -> service.merge(b, a, 1L), "反向合并会形成环");
    }

    @Test
    void mergeDeduplicatesSharedAliases() {
        long sourceId = seedSkill("Java编程", "TECH");
        long targetId = seedSkill("Java", "TECH");
        jdbc.update("INSERT INTO skill_alias (skill_id, alias_name, alias_type) VALUES (?, 'Java', 'SYNONYM')",
                sourceId);
        jdbc.update("INSERT INTO skill_alias (skill_id, alias_name, alias_type) VALUES (?, 'Java', 'SYNONYM')",
                targetId);

        service.merge(sourceId, targetId, 1L);

        Integer duplicates = jdbc.queryForObject(
                "SELECT COUNT(*) FROM skill_alias WHERE skill_id = ? AND alias_name = 'Java'",
                Integer.class, targetId);
        assertEquals(Integer.valueOf(1), duplicates, "合并后同一别名不得重复");
    }

    @Test
    void addAliasRejectsDuplicates() {
        long skillId = seedSkill("Java", "TECH");
        long aliasId = service.addAlias(skillId, "JAVA", "SYNONYM", 5L);
        assertNotNull(Long.valueOf(aliasId));
        assertThrows(IllegalArgumentException.class,
                () -> service.addAlias(skillId, "JAVA", "SYNONYM", 5L));
    }

    private long seedSkill(String name, String type) {
        long sourceId = seedSource();
        // skill_code 在 utf8mb4_0900_ai_ci 下大小写不敏感，直接拼名称会让 JAVA/Java 撞唯一键
        String code = "S-" + SEQ.incrementAndGet() + "-" + name;
        jdbc.update("INSERT INTO skill (skill_code, skill_name, skill_type, category_code, status,"
                        + " source_id, imported_at, imported_by, version_no)"
                        + " VALUES (?, ?, ?, 'LANG', 'ACTIVE', ?, CURRENT_TIMESTAMP(3), 1, 1)",
                code, name, type, sourceId);
        return jdbc.queryForObject("SELECT id FROM skill WHERE skill_name = ?", Long.class, name);
    }

    private long seedSource() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM data_source", Integer.class);
        if (count != null && count > 0) {
            return jdbc.queryForObject("SELECT id FROM data_source LIMIT 1", Long.class);
        }
        jdbc.update("INSERT INTO data_source (source_code, source_name, source_type, authorized,"
                + " authorization_date, status) VALUES ('SEED', '种子来源', 'MANUAL', 1, CURRENT_DATE, 'ACTIVE')");
        return jdbc.queryForObject("SELECT id FROM data_source WHERE source_code = 'SEED'", Long.class);
    }

    private long seedJob() {
        long sourceId = seedSource();
        jdbc.update("INSERT INTO enterprise (enterprise_name, region_province, region_city, source_id,"
                + " imported_at, imported_by, name_norm, data_status)"
                + " VALUES ('示例企业', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, '示例企业', 'ACTIVE')",
                sourceId);
        long enterpriseId = jdbc.queryForObject(
                "SELECT id FROM enterprise WHERE enterprise_name = '示例企业'", Long.class);
        jdbc.update("INSERT INTO job (enterprise_id, job_name, job_name_norm, region_province, region_city,"
                + " source_id, imported_at, imported_by, data_status)"
                + " VALUES (?, 'Java开发', 'java开发', '江苏省', '南京市', ?, CURRENT_TIMESTAMP(3), 1, 'ACTIVE')",
                enterpriseId, sourceId);
        return jdbc.queryForObject("SELECT id FROM job WHERE job_name = 'Java开发'", Long.class);
    }

    private JsonNode snapshotOf(long skillId) {
        String json = jdbc.queryForObject(
                "SELECT snapshot FROM record_version WHERE entity_type = 'SKILL' AND entity_id = ?"
                        + " ORDER BY version_no DESC LIMIT 1", String.class, skillId);
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException("快照不是合法 JSON：" + json, ex);
        }
    }
}
