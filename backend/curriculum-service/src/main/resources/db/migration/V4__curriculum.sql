-- Implements: [T007][TABLE-21..26] curriculum_db V4：课程、知识点、课程-知识点、技能-知识点、案例资源及关联。
-- 跨 schema 列（data_db.skill / data_source、system_db.sys_user）只做逻辑引用，不建外键。
-- INDEX-38（全文检索）因 TBD-04 未决，不创建。

CREATE TABLE course (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-258 主键',
    course_code VARCHAR(32)     NOT NULL COMMENT 'FIELD-259 课程编码',
    course_name VARCHAR(200)    NOT NULL COMMENT 'FIELD-260 课程名称',
    major_code  VARCHAR(20)     NOT NULL DEFAULT 'SOFTWARE_ENG' COMMENT 'FIELD-261 所属专业',
    credit      DECIMAL(4, 1)   NULL COMMENT 'FIELD-262 学分',
    hours       SMALLINT UNSIGNED NULL COMMENT 'FIELD-263 学时',
    description TEXT            NULL COMMENT 'FIELD-264 课程简介',
    status      ENUM('ACTIVE','DISABLED') NOT NULL DEFAULT 'ACTIVE' COMMENT 'FIELD-265 状态',
    version_no  INT UNSIGNED    NOT NULL DEFAULT 1 COMMENT 'FIELD-266 版本号',
    updated_by  BIGINT UNSIGNED NULL COMMENT 'FIELD-267 最后修改人（逻辑引用 system_db.sys_user.id）',
    updated_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-268 最后修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_code (course_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-21 课程';

CREATE TABLE knowledge_point (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-269 主键',
    kp_code     VARCHAR(32)     NOT NULL COMMENT 'FIELD-270 知识点编码',
    kp_name     VARCHAR(200)    NOT NULL COMMENT 'FIELD-271 名称',
    kp_type     ENUM('KNOWLEDGE','SKILL','TOOL','ENGINEERING') NOT NULL COMMENT 'FIELD-272 类型',
    stage       ENUM('REQUIREMENT','DESIGN','CODING','TESTING','DEPLOY','MAINTENANCE') NULL COMMENT 'FIELD-273 软件工程阶段',
    difficulty  ENUM('BASIC','INTERMEDIATE','ADVANCED') NULL COMMENT 'FIELD-274 难度',
    description VARCHAR(500)    NULL COMMENT 'FIELD-275 说明',
    status      ENUM('ACTIVE','DISABLED') NOT NULL DEFAULT 'ACTIVE' COMMENT 'FIELD-276 状态',
    created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-277 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_kp_code (kp_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-22 知识技能点';

CREATE TABLE course_kp (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-278 主键',
    course_id      BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-279 课程',
    kp_id          BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-280 知识点',
    coverage_level ENUM('FULL','PARTIAL','MENTION') NOT NULL DEFAULT 'PARTIAL' COMMENT 'FIELD-281 覆盖程度',
    weight         DECIMAL(4, 2)   NULL COMMENT 'FIELD-282 权重 0-1',
    updated_by     BIGINT UNSIGNED NULL COMMENT 'FIELD-283 修改人（逻辑引用 system_db.sys_user.id）',
    updated_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-284 修改时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_kp (course_id, kp_id),
    CONSTRAINT fk_course_kp_course FOREIGN KEY (course_id) REFERENCES course (id),
    CONSTRAINT fk_course_kp_kp FOREIGN KEY (kp_id) REFERENCES knowledge_point (id),
    CONSTRAINT ck_course_kp_weight CHECK (weight IS NULL OR (weight >= 0 AND weight <= 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-23 课程—知识点';

CREATE TABLE skill_kp (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-285 主键',
    skill_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-286 技能（逻辑引用 data_db.skill.id）',
    kp_id          BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-287 知识点',
    mapping_source ENUM('MANUAL','AI') NOT NULL DEFAULT 'MANUAL' COMMENT 'FIELD-288 映射来源',
    confidence     DECIMAL(4, 3)   NULL COMMENT 'FIELD-289 置信度',
    created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-290 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_skill_kp (skill_id, kp_id),
    KEY idx_skill_kp_kp (kp_id),
    CONSTRAINT fk_skill_kp_kp FOREIGN KEY (kp_id) REFERENCES knowledge_point (id),
    CONSTRAINT ck_skill_kp_confidence CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-24 技能—知识点';

CREATE TABLE case_resource (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-291 主键',
    resource_code VARCHAR(40)     NOT NULL COMMENT 'FIELD-292 资源编码',
    title         VARCHAR(200)    NOT NULL COMMENT 'FIELD-293 标题',
    resource_type ENUM('CASE','PROJECT','LAB','DATASET','DOC') NOT NULL DEFAULT 'CASE' COMMENT 'FIELD-294 资源类型',
    stage         ENUM('REQUIREMENT','DESIGN','CODING','TESTING','DEPLOY','MAINTENANCE','FULL') NOT NULL DEFAULT 'FULL'
                  COMMENT 'FIELD-295 覆盖环节',
    description   TEXT            NULL COMMENT 'FIELD-296 说明',
    storage_path  VARCHAR(500)    NOT NULL COMMENT 'FIELD-297 存储位置',
    file_hash     CHAR(64)        NULL COMMENT 'FIELD-298 文件摘要',
    file_size     BIGINT UNSIGNED NULL COMMENT 'FIELD-299 字节数',
    mime_type     VARCHAR(100)    NULL COMMENT 'FIELD-300 MIME 类型',
    version_no    INT UNSIGNED    NOT NULL DEFAULT 1 COMMENT 'FIELD-301 版本号',
    status        ENUM('DRAFT','PUBLISHED','DISABLED') NOT NULL DEFAULT 'DRAFT' COMMENT 'FIELD-302 状态',
    uploader_id   BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-303 上传人（逻辑引用 system_db.sys_user.id）',
    uploaded_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-304 上传时间',
    source_id     BIGINT UNSIGNED NULL COMMENT 'FIELD-305 来源（逻辑引用 data_db.data_source.id）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_resource_code (resource_code),
    KEY idx_case_stage (stage, status),
    KEY idx_case_title (title)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-25 案例资源';

CREATE TABLE case_resource_kp (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-306 主键',
    resource_id   BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-307 资源',
    kp_id         BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-308 知识点',
    relation_note VARCHAR(255)    NULL COMMENT 'FIELD-309 关联说明',
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-310 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_resource_kp (resource_id, kp_id),
    CONSTRAINT fk_resource_kp_resource FOREIGN KEY (resource_id) REFERENCES case_resource (id),
    CONSTRAINT fk_resource_kp_kp FOREIGN KEY (kp_id) REFERENCES knowledge_point (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-26 资源—知识点';
