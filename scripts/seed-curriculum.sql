-- 课程覆盖与案例资源的演示种子（T055 演示用，可重复执行）
SET NAMES utf8mb4;

-- 技能（data_db）：来源挂到已授权的 ZL2024 上，保证 INV-07 的准入链路成立
INSERT IGNORE INTO data_db.skill
    (skill_code, skill_name, skill_type, category_code, definition, status, source_id, imported_at, imported_by)
SELECT 'SK-JAVA', 'Java', 'TECH', 'LANG', 'Java 语言与面向对象基础', 'ACTIVE', d.id, NOW(3), 0
FROM data_db.data_source d WHERE d.source_code = 'ZL2024';

INSERT IGNORE INTO data_db.skill
    (skill_code, skill_name, skill_type, category_code, definition, status, source_id, imported_at, imported_by)
SELECT 'SK-SQL', 'SQL', 'TECH', 'DB', '关系型查询与优化', 'ACTIVE', d.id, NOW(3), 0
FROM data_db.data_source d WHERE d.source_code = 'ZL2024';

INSERT IGNORE INTO data_db.skill
    (skill_code, skill_name, skill_type, category_code, definition, status, source_id, imported_at, imported_by)
SELECT 'SK-TEST', '软件测试', 'ENGINEERING', 'QA', '单元测试与用例设计', 'ACTIVE', d.id, NOW(3), 0
FROM data_db.data_source d WHERE d.source_code = 'ZL2024';

INSERT IGNORE INTO data_db.skill
    (skill_code, skill_name, skill_type, category_code, definition, status, source_id, imported_at, imported_by)
SELECT 'SK-TX', '事务与锁', 'TECH', 'DB', '事务隔离级别与并发控制', 'ACTIVE', d.id, NOW(3), 0
FROM data_db.data_source d WHERE d.source_code = 'ZL2024';

-- 课程与知识点（curriculum_db）
INSERT IGNORE INTO curriculum_db.course (course_code, course_name, major_code, credit, hours, description, status)
VALUES ('SE101', '程序设计基础', 'SOFTWARE_ENG', 4.0, 64, '面向对象与基础语法', 'ACTIVE'),
       ('SE201', '数据库原理', 'SOFTWARE_ENG', 3.5, 56, '关系模型、SQL 与事务', 'ACTIVE'),
       ('SE301', '软件测试', 'SOFTWARE_ENG', 3.0, 48, '测试设计与自动化', 'ACTIVE');

INSERT IGNORE INTO curriculum_db.knowledge_point (kp_code, kp_name, kp_type, stage, difficulty, status)
VALUES ('KP-01', '变量与类型', 'KNOWLEDGE', 'CODING', 'BASIC', 'ACTIVE'),
       ('KP-02', '控制结构', 'KNOWLEDGE', 'CODING', 'BASIC', 'ACTIVE'),
       ('KP-03', 'SQL 查询', 'SKILL', 'CODING', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-04', '索引与执行计划', 'KNOWLEDGE', 'CODING', 'ADVANCED', 'ACTIVE'),
       ('KP-05', '事务与锁', 'KNOWLEDGE', 'CODING', 'ADVANCED', 'ACTIVE'),
       ('KP-06', '单元测试', 'ENGINEERING', 'TESTING', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-07', '需求分析', 'KNOWLEDGE', 'REQUIREMENT', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-08', '用例建模', 'TOOL', 'REQUIREMENT', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-09', '系统设计', 'KNOWLEDGE', 'DESIGN', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-10', '设计模式', 'KNOWLEDGE', 'DESIGN', 'ADVANCED', 'ACTIVE'),
       ('KP-11', 'Git 协作', 'TOOL', 'CODING', 'BASIC', 'ACTIVE'),
       ('KP-12', '代码评审', 'ENGINEERING', 'CODING', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-13', 'REST API 设计', 'SKILL', 'DESIGN', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-14', '单元测试框架', 'TOOL', 'TESTING', 'BASIC', 'ACTIVE'),
       ('KP-15', '接口自动化测试', 'SKILL', 'TESTING', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-16', '性能测试', 'SKILL', 'TESTING', 'ADVANCED', 'ACTIVE'),
       ('KP-17', 'CI/CD 流水线', 'ENGINEERING', 'DEPLOY', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-18', '容器化部署', 'TOOL', 'DEPLOY', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-19', '日志与监控', 'ENGINEERING', 'MAINTENANCE', 'INTERMEDIATE', 'ACTIVE'),
       ('KP-20', '缺陷定位与修复', 'SKILL', 'MAINTENANCE', 'ADVANCED', 'ACTIVE');

INSERT IGNORE INTO curriculum_db.course_kp (course_id, kp_id, coverage_level)
SELECT c.id, k.id, 'FULL'
FROM curriculum_db.course c JOIN curriculum_db.knowledge_point k
WHERE (c.course_code = 'SE101' AND k.kp_code IN ('KP-01', 'KP-02'))
   OR (c.course_code = 'SE301' AND k.kp_code = 'KP-06');

INSERT IGNORE INTO curriculum_db.course_kp (course_id, kp_id, coverage_level)
SELECT c.id, k.id, 'FULL'
FROM curriculum_db.course c JOIN curriculum_db.knowledge_point k
WHERE c.course_code = 'SE201' AND k.kp_code = 'KP-03';

INSERT IGNORE INTO curriculum_db.course_kp (course_id, kp_id, coverage_level)
SELECT c.id, k.id, 'PARTIAL'
FROM curriculum_db.course c JOIN curriculum_db.knowledge_point k
WHERE c.course_code = 'SE201' AND k.kp_code = 'KP-04';

-- 技能 ↔ 知识点：KP-05（事务与锁）没有任何课程覆盖，作为缺口演示
INSERT IGNORE INTO curriculum_db.skill_kp (skill_id, kp_id)
SELECT s.id, k.id
FROM data_db.skill s JOIN curriculum_db.knowledge_point k
WHERE (s.skill_code = 'SK-JAVA' AND k.kp_code IN ('KP-01', 'KP-02'))
   OR (s.skill_code = 'SK-SQL' AND k.kp_code IN ('KP-03', 'KP-04'))
   OR (s.skill_code = 'SK-TEST' AND k.kp_code = 'KP-06')
   OR (s.skill_code = 'SK-TX' AND k.kp_code = 'KP-05');
