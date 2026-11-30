-- Implements: [T004][TABLE-01..05] data_db V1：数据源、导入批次、企业、岗位、招聘需求。
-- Schema: data_db（由各服务 Flyway defaultSchema/createSchemas 创建；本脚本只建表）。
-- 约定：单库内建外键；跨 schema 只做逻辑引用（sys_user.* 不建 FK）。

CREATE TABLE data_source (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-001 主键',
    source_code        VARCHAR(32)     NOT NULL COMMENT 'FIELD-002 来源编码',
    source_name        VARCHAR(128)    NOT NULL COMMENT 'FIELD-003 来源名称',
    source_type        ENUM('GOV_STAT','PLATFORM_PUBLIC','INDUSTRY_REPORT','SCHOOL_COOP','PURCHASED','MANUAL')
                       NOT NULL COMMENT 'FIELD-004 来源类型',
    authorized         TINYINT(1)      NOT NULL DEFAULT 0 COMMENT 'FIELD-005 是否完成授权登记（INV-07）',
    authorization_doc  VARCHAR(255)    NULL COMMENT 'FIELD-006 授权依据（文件号/链接）',
    authorization_date DATE            NULL COMMENT 'FIELD-007 授权日期',
    authorized_by      BIGINT UNSIGNED NULL COMMENT 'FIELD-008 登记人（逻辑引用 system_db.sys_user.id）',
    compliance_note    TEXT            NULL COMMENT 'FIELD-009 合规使用说明与限制',
    collector_config   JSON            NULL COMMENT 'FIELD-010 配置化采集器参数',
    update_freq        ENUM('DAILY','WEEKLY','MONTHLY','QUARTERLY','YEARLY','MANUAL')
                       NOT NULL DEFAULT 'MANUAL' COMMENT 'FIELD-011 更新频率',
    status             ENUM('ACTIVE','SUSPENDED','RETIRED') NOT NULL DEFAULT 'ACTIVE' COMMENT 'FIELD-012 来源状态',
    PRIMARY KEY (id),
    UNIQUE KEY uk_source_code (source_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-01 数据来源';

CREATE TABLE import_batch (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-013 主键',
    batch_no       VARCHAR(40)     NOT NULL COMMENT 'FIELD-014 批次号',
    source_id      BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-015 数据来源',
    import_mode    ENUM('COLLECTOR','TEMPLATE','API','MANUAL') NOT NULL COMMENT 'FIELD-016 导入方式',
    file_name      VARCHAR(255)    NULL COMMENT 'FIELD-017 原始文件名',
    file_hash      CHAR(64)        NULL COMMENT 'FIELD-018 原始文件摘要（INV-08 幂等）',
    total_rows     INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-019 提交行数',
    success_rows   INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-020 成功行数',
    failed_rows    INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-021 失败行数',
    duplicate_rows INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-022 合并的重复行数',
    status         ENUM('PENDING','VALIDATING','IMPORTED','PARTIAL','REJECTED','ROLLED_BACK','REVIEWING')
                   NOT NULL DEFAULT 'PENDING' COMMENT 'FIELD-023 批次状态（含覆盖导入复核）',
    reject_reason  VARCHAR(255)    NULL COMMENT 'FIELD-024 拒绝原因',
    operator_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-025 操作人（逻辑引用 system_db.sys_user.id）',
    started_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-026 开始时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_no (batch_no),
    KEY idx_batch_source_time (source_id, started_at),
    CONSTRAINT fk_batch_source FOREIGN KEY (source_id) REFERENCES data_source (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-02 导入批次';

CREATE TABLE enterprise (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-027 主键',
    enterprise_name VARCHAR(200)    NOT NULL COMMENT 'FIELD-028 企业名称',
    unified_code    VARCHAR(18)     NULL COMMENT 'FIELD-029 统一社会信用代码',
    region_province VARCHAR(20)     NOT NULL COMMENT 'FIELD-030 省',
    region_city     VARCHAR(20)     NOT NULL COMMENT 'FIELD-031 市',
    industry_code   VARCHAR(20)     NOT NULL DEFAULT 'SOFTWARE_IT' COMMENT 'FIELD-032 行业编码',
    scale           ENUM('MICRO','SMALL','MEDIUM','LARGE','UNKNOWN') NOT NULL DEFAULT 'UNKNOWN'
                    COMMENT 'FIELD-033 企业规模',
    business_scope  TEXT            NULL COMMENT 'FIELD-034 经营范围',
    source_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-035 来源',
    batch_id        BIGINT UNSIGNED NULL COMMENT 'FIELD-036 导入批次',
    imported_at     DATETIME(3)     NOT NULL COMMENT 'FIELD-037 入库时间',
    imported_by     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-038 入库操作人（逻辑引用 system_db.sys_user.id）',
    data_status     ENUM('ACTIVE','PENDING_COMPLETE','MERGED','DELETED') NOT NULL DEFAULT 'PENDING_COMPLETE'
                    COMMENT 'FIELD-039 数据状态（逻辑失效）',
    quality_score   DECIMAL(5, 2)   NULL COMMENT 'FIELD-040 质量评分 0-100',
    merged_into_id  BIGINT UNSIGNED NULL COMMENT 'FIELD-041 合并去向',
    name_norm       VARCHAR(200)    NOT NULL COMMENT 'FIELD-412 企业名归一去重键',
    PRIMARY KEY (id),
    UNIQUE KEY uk_enterprise_code (unified_code),
    KEY idx_enterprise_region (region_province, region_city),
    KEY idx_enterprise_name_norm (name_norm),
    CONSTRAINT fk_enterprise_source FOREIGN KEY (source_id) REFERENCES data_source (id),
    CONSTRAINT fk_enterprise_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id),
    CONSTRAINT fk_enterprise_merged FOREIGN KEY (merged_into_id) REFERENCES enterprise (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-03 企业';

CREATE TABLE job (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-042 主键',
    enterprise_id   BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-043 所属企业',
    job_name        VARCHAR(200)    NOT NULL COMMENT 'FIELD-044 原始岗位名称',
    job_name_norm   VARCHAR(200)    NOT NULL COMMENT 'FIELD-045 归一化岗位名称（去重键）',
    job_family      VARCHAR(64)     NULL COMMENT 'FIELD-046 岗位族',
    description     TEXT            NULL COMMENT 'FIELD-047 岗位职责原文',
    requirement     TEXT            NULL COMMENT 'FIELD-048 任职要求原文',
    region_province VARCHAR(20)     NOT NULL COMMENT 'FIELD-049 省',
    region_city     VARCHAR(20)     NOT NULL COMMENT 'FIELD-050 市',
    source_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-051 来源',
    batch_id        BIGINT UNSIGNED NULL COMMENT 'FIELD-052 导入批次',
    imported_at     DATETIME(3)     NOT NULL COMMENT 'FIELD-053 入库时间',
    imported_by     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-054 入库操作人（逻辑引用 system_db.sys_user.id）',
    data_status     ENUM('ACTIVE','PENDING_COMPLETE','MERGED','DELETED') NOT NULL DEFAULT 'PENDING_COMPLETE'
                    COMMENT 'FIELD-055 数据状态',
    quality_score   DECIMAL(5, 2)   NULL COMMENT 'FIELD-056 质量评分',
    extract_status  ENUM('NOT_STARTED','QUEUED','RUNNING','DONE','FAILED') NOT NULL DEFAULT 'NOT_STARTED'
                    COMMENT 'FIELD-057 抽取状态',
    PRIMARY KEY (id),
    KEY idx_job_enterprise (enterprise_id),
    KEY idx_job_norm_region (job_name_norm, region_province, region_city),
    CONSTRAINT fk_job_enterprise FOREIGN KEY (enterprise_id) REFERENCES enterprise (id),
    CONSTRAINT fk_job_source FOREIGN KEY (source_id) REFERENCES data_source (id),
    CONSTRAINT fk_job_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-04 岗位';

CREATE TABLE job_posting (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-058 主键',
    job_id          BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-059 对应岗位',
    external_id     VARCHAR(128)    NULL COMMENT 'FIELD-060 来源站内 ID',
    source_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-061 来源',
    batch_id        BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-062 导入批次',
    region_province VARCHAR(20)     NOT NULL COMMENT 'FIELD-063 省',
    region_city     VARCHAR(20)     NOT NULL COMMENT 'FIELD-064 市',
    education       ENUM('UNLIMITED','JUNIOR','HIGH_SCHOOL','SECONDARY','COLLEGE','BACHELOR','MASTER','DOCTOR','EMBA')
                    NOT NULL DEFAULT 'UNLIMITED' COMMENT 'FIELD-065 学历要求（归一后）',
    experience_min  TINYINT UNSIGNED NULL COMMENT 'FIELD-066 经验下限（年）',
    experience_max  TINYINT UNSIGNED NULL COMMENT 'FIELD-067 经验上限（年）',
    salary_min      INT UNSIGNED    NULL COMMENT 'FIELD-068 薪资下限（元/月）',
    salary_max      INT UNSIGNED    NULL COMMENT 'FIELD-069 薪资上限（元/月）',
    salary_negotiable TINYINT(1)    NOT NULL DEFAULT 0 COMMENT 'FIELD-070 是否面议',
    headcount       SMALLINT UNSIGNED NULL COMMENT 'FIELD-071 招聘人数',
    publish_date    DATE            NULL COMMENT 'FIELD-072 发布时间',
    expire_date     DATE            NULL COMMENT 'FIELD-073 截止时间',
    posting_url     VARCHAR(500)    NULL COMMENT 'FIELD-074 原始链接',
    status          ENUM('ACTIVE','CLOSED','EXPIRED') NOT NULL DEFAULT 'ACTIVE' COMMENT 'FIELD-075 需求状态',
    imported_at     DATETIME(3)     NOT NULL COMMENT 'FIELD-076 入库时间',
    imported_by     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-077 入库操作人（逻辑引用 system_db.sys_user.id）',
    education_raw   VARCHAR(32)     NULL COMMENT 'FIELD-413 原文学历',
    experience_raw  VARCHAR(32)     NULL COMMENT 'FIELD-414 原文经验',
    posting_type    ENUM('FULL_TIME','INTERNSHIP','PART_TIME','CAMPUS','OTHER') NOT NULL DEFAULT 'OTHER'
                    COMMENT 'FIELD-415 招聘类别',
    job_category    VARCHAR(64)     NULL COMMENT 'FIELD-416 来源初级分类',
    publish_year    SMALLINT UNSIGNED NULL COMMENT 'FIELD-417 发布年份',
    dedupe_key      CHAR(32)        NOT NULL COMMENT 'FIELD-418 幂等键（企业+岗位+城市+发布日 MD5）',
    import_row_no   INT UNSIGNED    NULL COMMENT 'FIELD-419 源文件行号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_posting_source_ext (source_id, external_id),
    UNIQUE KEY uk_posting_dedupe (dedupe_key),
    KEY idx_posting_job_date (job_id, publish_date),
    KEY idx_posting_region_date (region_province, region_city, publish_date),
    CONSTRAINT fk_posting_job FOREIGN KEY (job_id) REFERENCES job (id),
    CONSTRAINT fk_posting_source FOREIGN KEY (source_id) REFERENCES data_source (id),
    CONSTRAINT fk_posting_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id),
    CONSTRAINT ck_salary_range CHECK (salary_min IS NULL OR salary_max IS NULL OR salary_min <= salary_max),
    CONSTRAINT ck_experience_range CHECK (experience_min IS NULL OR experience_max IS NULL OR experience_min <= experience_max),
    CONSTRAINT ck_headcount CHECK (headcount IS NULL OR headcount >= 1),
    CONSTRAINT ck_publish_year CHECK (publish_year IS NULL OR publish_year BETWEEN 2000 AND 2100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-05 招聘需求';
