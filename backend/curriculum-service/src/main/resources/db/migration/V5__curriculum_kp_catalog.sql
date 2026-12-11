-- Implements: [T082][AC-29] 扩充默认知识点目录，覆盖需求→设计→编码→测试→部署→运维全链路。
-- 只写 curriculum_db.knowledge_point；技能关联留给教师/专业负责人在「知识点」页按需建立，
-- 避免在迁移里硬编码 data_db.skill 的 ID（测试容器不建 data_db）。
INSERT IGNORE INTO knowledge_point (kp_code, kp_name, kp_type, stage, difficulty, description, status)
VALUES
    ('KP-07', '需求分析', 'KNOWLEDGE', 'REQUIREMENT', 'INTERMEDIATE', '从干系人诉求提炼功能与非功能需求', 'ACTIVE'),
    ('KP-08', '用例建模', 'TOOL', 'REQUIREMENT', 'INTERMEDIATE', '用用例图与用例规约描述系统边界', 'ACTIVE'),
    ('KP-09', '系统设计', 'KNOWLEDGE', 'DESIGN', 'INTERMEDIATE', '分层、模块划分与接口契约设计', 'ACTIVE'),
    ('KP-10', '设计模式', 'KNOWLEDGE', 'DESIGN', 'ADVANCED', '常用创建型、结构型与行为型模式', 'ACTIVE'),
    ('KP-11', 'Git 协作', 'TOOL', 'CODING', 'BASIC', '分支策略、提交规范与冲突处理', 'ACTIVE'),
    ('KP-12', '代码评审', 'ENGINEERING', 'CODING', 'INTERMEDIATE', '评审清单、可读性与合宪性检查', 'ACTIVE'),
    ('KP-13', 'REST API 设计', 'SKILL', 'DESIGN', 'INTERMEDIATE', '资源建模、状态码与错误契约', 'ACTIVE'),
    ('KP-14', '单元测试框架', 'TOOL', 'TESTING', 'BASIC', 'JUnit/Vitest 的断言、夹具与隔离', 'ACTIVE'),
    ('KP-15', '接口自动化测试', 'SKILL', 'TESTING', 'INTERMEDIATE', '契约测试与端到端回归编排', 'ACTIVE'),
    ('KP-16', '性能测试', 'SKILL', 'TESTING', 'ADVANCED', '基准、压测与瓶颈定位', 'ACTIVE'),
    ('KP-17', 'CI/CD 流水线', 'ENGINEERING', 'DEPLOY', 'INTERMEDIATE', '构建、测试、制品与发布门禁', 'ACTIVE'),
    ('KP-18', '容器化部署', 'TOOL', 'DEPLOY', 'INTERMEDIATE', 'Docker Compose 与配置外置', 'ACTIVE'),
    ('KP-19', '日志与监控', 'ENGINEERING', 'MAINTENANCE', 'INTERMEDIATE', '结构化日志、指标与告警', 'ACTIVE'),
    ('KP-20', '缺陷定位与修复', 'SKILL', 'MAINTENANCE', 'ADVANCED', '复现、二分定位与回归验证', 'ACTIVE');
