-- Implements: [T005][TABLE-06..10][TABLE-13..14][TABLE-27..30][TABLE-38] data_db V2：
-- 技能与岗位技能、记录版本、质量问题、统计快照/结果、调整建议链路、区域字典。
-- 注意：跨 schema 列（sys_user.*、curriculum_db.course.id、ai_db.forecast_result.id）只做逻辑引用，不建外键。

CREATE TABLE skill (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-078 主键',
    skill_code    VARCHAR(20)     NOT NULL COMMENT 'FIELD-079 技能编码',
    skill_name    VARCHAR(100)    NOT NULL COMMENT 'FIELD-080 标准名称',
    skill_type    ENUM('TECH','TOOL','ENGINEERING','DOMAIN','GENERAL') NOT NULL COMMENT 'FIELD-081 技能类型',
    category_code VARCHAR(32)     NOT NULL COMMENT 'FIELD-082 分类编码',
    definition    VARCHAR(500)    NULL COMMENT 'FIELD-083 定义',
    status        ENUM('PENDING','ACTIVE','MERGED','DISABLED') NOT NULL DEFAULT 'PENDING' COMMENT 'FIELD-084 状态',
    merged_into_id BIGINT UNSIGNED NULL COMMENT 'FIELD-085 合并去向',
    source_id     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-086 来源',
    batch_id      BIGINT UNSIGNED NULL COMMENT 'FIELD-087 批次',
    imported_at   DATETIME(3)     NOT NULL COMMENT 'FIELD-088 入库时间',
    imported_by   BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-089 操作人（逻辑引用 system_db.sys_user.id）',
    version_no    INT UNSIGNED    NOT NULL DEFAULT 1 COMMENT 'FIELD-090 当前版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_skill_code (skill_code),
    UNIQUE KEY uk_skill_name (skill_name),
    KEY idx_skill_type_status (skill_type, status),
    CONSTRAINT fk_skill_merged FOREIGN KEY (merged_into_id) REFERENCES skill (id),
    CONSTRAINT fk_skill_source FOREIGN KEY (source_id) REFERENCES data_source (id),
    CONSTRAINT fk_skill_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-06 技能';

CREATE TABLE skill_alias (
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-091 主键',
    skill_id     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-092 标准技能',
    alias_name   VARCHAR(100)    NOT NULL COMMENT 'FIELD-093 别名原文',
    alias_type   ENUM('SYNONYM','ABBR','TYPO','EN','ZH') NOT NULL DEFAULT 'SYNONYM' COMMENT 'FIELD-094 别名类型',
    merge_source ENUM('IMPORT','AI','MANUAL') NOT NULL DEFAULT 'MANUAL' COMMENT 'FIELD-095 归并来源',
    operator_id  BIGINT UNSIGNED NULL COMMENT 'FIELD-096 操作人（逻辑引用 system_db.sys_user.id）',
    created_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-097 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_alias_skill_name (skill_id, alias_name),
    CONSTRAINT fk_alias_skill FOREIGN KEY (skill_id) REFERENCES skill (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-07 技能同义映射';

CREATE TABLE job_skill (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-098 主键',
    job_id           BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-099 岗位',
    skill_id         BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-100 技能',
    posting_id       BIGINT UNSIGNED NULL COMMENT 'FIELD-101 来源招聘需求',
    requirement_level ENUM('MUST','NICE','MENTION') NOT NULL DEFAULT 'MENTION' COMMENT 'FIELD-102 必须/加分/仅提及',
    extract_source   ENUM('AI','MANUAL','IMPORT') NOT NULL DEFAULT 'MANUAL' COMMENT 'FIELD-103 产生方式',
    confidence       DECIMAL(4, 3)   NULL COMMENT 'FIELD-104 抽取置信度 0-1',
    field_risk       ENUM('KEY','LOW') NOT NULL DEFAULT 'KEY' COMMENT 'FIELD-105 关键/低风险字段',
    review_status    ENUM('PENDING','APPROVED','REJECTED','AUTO_APPROVED') NOT NULL DEFAULT 'PENDING'
                     COMMENT 'FIELD-106 复核状态',
    review_note      VARCHAR(255)    NULL COMMENT 'FIELD-107 复核说明',
    model_version    VARCHAR(64)     NULL COMMENT 'FIELD-108 抽取模型版本',
    reviewed_by      BIGINT UNSIGNED NULL COMMENT 'FIELD-109 复核人（逻辑引用 system_db.sys_user.id）',
    reviewed_at      DATETIME(3)     NULL COMMENT 'FIELD-110 复核时间',
    stat_eligible    TINYINT(1) GENERATED ALWAYS AS (review_status IN ('APPROVED','AUTO_APPROVED')) STORED
                     COMMENT 'FIELD-111 是否可进统计（生成列，INV-04）',
    created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-112 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_job_skill (job_id, skill_id, posting_id),
    KEY idx_job_skill_skill (skill_id, stat_eligible),
    KEY idx_job_skill_review (review_status, field_risk),
    CONSTRAINT fk_job_skill FOREIGN KEY (job_id) REFERENCES job (id),
    CONSTRAINT fk_skill_job_skill FOREIGN KEY (skill_id) REFERENCES skill (id),
    CONSTRAINT fk_posting_job_skill FOREIGN KEY (posting_id) REFERENCES job_posting (id),
    CONSTRAINT ck_confidence CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-08 岗位—技能要求';

CREATE TABLE record_version (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-113 主键',
    entity_type    ENUM('ENTERPRISE','JOB','POSTING','SKILL','COURSE','KNOWLEDGE_POINT','CASE_RESOURCE','PROPOSAL')
                   NOT NULL COMMENT 'FIELD-114 实体类型',
    entity_id      BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-115 实体主键（多态）',
    version_no     INT UNSIGNED    NOT NULL COMMENT 'FIELD-116 版本号',
    snapshot       JSON            NOT NULL COMMENT 'FIELD-117 变更后完整快照',
    changed_fields JSON            NULL COMMENT 'FIELD-118 变更字段列表',
    change_type    ENUM('CREATE','UPDATE','MERGE','DELETE') NOT NULL COMMENT 'FIELD-119 变更类型',
    batch_id       BIGINT UNSIGNED NULL COMMENT 'FIELD-120 关联批次',
    operator_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-121 操作人（逻辑引用 system_db.sys_user.id）',
    created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-122 变更时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_record_version (entity_type, entity_id, version_no),
    CONSTRAINT fk_record_version_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-09 记录版本';

CREATE TABLE quality_issue (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-123 主键',
    entity_type VARCHAR(32)     NOT NULL COMMENT 'FIELD-124 实体类型',
    entity_id   BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-125 实体主键',
    batch_id    BIGINT UNSIGNED NULL COMMENT 'FIELD-126 批次',
    issue_type  ENUM('MISSING','DUPLICATE','OUTLIER','CONFLICT','STALE','UNVERIFIABLE_SOURCE') NOT NULL
                COMMENT 'FIELD-127 问题类型',
    severity    ENUM('LOW','MEDIUM','HIGH') NOT NULL DEFAULT 'MEDIUM' COMMENT 'FIELD-128 严重度',
    field_name  VARCHAR(64)     NULL COMMENT 'FIELD-129 涉及字段',
    description VARCHAR(500)    NULL COMMENT 'FIELD-130 问题描述',
    status      ENUM('OPEN','PROCESSING','RESOLVED','IGNORED') NOT NULL DEFAULT 'OPEN' COMMENT 'FIELD-131 处理状态',
    resolution  VARCHAR(500)    NULL COMMENT 'FIELD-132 处理结果',
    handler_id  BIGINT UNSIGNED NULL COMMENT 'FIELD-133 处理人（逻辑引用 system_db.sys_user.id）',
    handled_at  DATETIME(3)     NULL COMMENT 'FIELD-134 处理时间',
    PRIMARY KEY (id),
    KEY idx_quality_status (status, severity),
    KEY idx_quality_batch (batch_id),
    CONSTRAINT fk_quality_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-10 数据质量问题';

CREATE TABLE stat_snapshot (
    id                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-162 主键',
    snapshot_no          VARCHAR(40)     NOT NULL COMMENT 'FIELD-163 快照号',
    metric_code          ENUM('JOB_HEAT','SKILL_HEAT','SKILL_TREND','SKILL_ASSOC','COURSE_COVERAGE') NOT NULL
                         COMMENT 'FIELD-164 指标编码',
    scope                JSON            NOT NULL COMMENT 'FIELD-165 范围',
    window_start         DATE            NOT NULL COMMENT 'FIELD-166 时间窗口起',
    window_end           DATE            NOT NULL COMMENT 'FIELD-167 时间窗口止',
    caliber_note         TEXT            NOT NULL COMMENT 'FIELD-168 统计口径说明',
    source_batch_ids     JSON            NOT NULL COMMENT 'FIELD-169 参与计算的批次',
    status               ENUM('BUILDING','READY','FAILED','SUPERSEDED') NOT NULL DEFAULT 'BUILDING'
                         COMMENT 'FIELD-170 状态',
    built_at             DATETIME(3)     NULL COMMENT 'FIELD-171 生成时间',
    operator_id          BIGINT UNSIGNED NULL COMMENT 'FIELD-172 发起人（逻辑引用 system_db.sys_user.id）',
    previous_snapshot_id BIGINT UNSIGNED NULL COMMENT 'FIELD-173 口径变更前快照',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stat_snapshot_no (snapshot_no),
    KEY idx_stat_snapshot_metric (metric_code, window_start),
    CONSTRAINT fk_snapshot_previous FOREIGN KEY (previous_snapshot_id) REFERENCES stat_snapshot (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-13 统计快照';

CREATE TABLE stat_result (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-174 主键',
    snapshot_id BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-175 统计快照',
    entity_type ENUM('JOB','SKILL','JOB_SKILL') NOT NULL COMMENT 'FIELD-176 统计对象类型',
    entity_id   BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-177 对象主键',
    region_code VARCHAR(20)     NOT NULL COMMENT 'FIELD-178 区域编码',
    period      DATE            NOT NULL COMMENT 'FIELD-179 统计周期',
    metric_value DECIMAL(18, 4) NOT NULL COMMENT 'FIELD-180 指标值',
    rank_no     INT UNSIGNED    NULL COMMENT 'FIELD-181 排名',
    extra       JSON            NULL COMMENT 'FIELD-182 关联/趋势附加指标',
    PRIMARY KEY (id),
    UNIQUE KEY uk_stat_result (snapshot_id, entity_type, entity_id, region_code, period),
    KEY idx_stat_result_entity (entity_type, entity_id, period),
    CONSTRAINT fk_stat_result_snapshot FOREIGN KEY (snapshot_id) REFERENCES stat_snapshot (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-14 统计结果';

CREATE TABLE adjustment_proposal (
    id                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-311 主键',
    proposal_no           VARCHAR(40)     NOT NULL COMMENT 'FIELD-312 建议编号',
    academic_year         VARCHAR(9)      NOT NULL COMMENT 'FIELD-313 学年',
    proposal_type         ENUM('ADD_COURSE','REMOVE_COURSE','ADJUST_CONTENT','ADD_PROJECT','ADJUST_DIRECTION')
                          NOT NULL COMMENT 'FIELD-314 建议类型',
    title                 VARCHAR(200)    NOT NULL COMMENT 'FIELD-315 标题',
    content               TEXT            NOT NULL COMMENT 'FIELD-316 建议内容',
    affected_major        VARCHAR(64)     NOT NULL DEFAULT 'SOFTWARE_ENG' COMMENT 'FIELD-317 影响专业',
    affected_course_id    BIGINT UNSIGNED NULL COMMENT 'FIELD-318 影响课程（逻辑引用 curriculum_db.course.id）',
    rationale             TEXT            NULL COMMENT 'FIELD-319 理由',
    evidence_status       ENUM('SUFFICIENT','INSUFFICIENT') NOT NULL DEFAULT 'SUFFICIENT' COMMENT 'FIELD-320 依据是否充分',
    review_status         ENUM('DRAFT','SUBMITTED','APPROVED','REJECTED','OBSERVED') NOT NULL DEFAULT 'DRAFT'
                          COMMENT 'FIELD-321 评审状态',
    proposer_id           BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-322 提出人（逻辑引用 system_db.sys_user.id）',
    created_at            DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-323 创建时间',
    published_at          DATETIME(3)     NULL COMMENT 'FIELD-324 发布/归档时间',
    version_no            INT UNSIGNED    NOT NULL DEFAULT 1 COMMENT 'FIELD-325 版本号',
    previous_version_id   BIGINT UNSIGNED NULL COMMENT 'FIELD-326 上一版本',
    PRIMARY KEY (id),
    UNIQUE KEY uk_proposal_no (proposal_no),
    KEY idx_proposal_year_status (academic_year, review_status),
    CONSTRAINT fk_proposal_previous FOREIGN KEY (previous_version_id) REFERENCES adjustment_proposal (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-27 专业调整建议';

CREATE TABLE proposal_evidence (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-327 主键',
    proposal_id        BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-328 建议',
    evidence_type      ENUM('STAT','FORECAST','COURSE_GAP','DATA') NOT NULL COMMENT 'FIELD-329 依据类型',
    stat_snapshot_id   BIGINT UNSIGNED NULL COMMENT 'FIELD-330 统计快照',
    forecast_result_id BIGINT UNSIGNED NULL COMMENT 'FIELD-331 预测结果（逻辑引用 ai_db.forecast_result.id）',
    record_version_id  BIGINT UNSIGNED NULL COMMENT 'FIELD-332 原始数据版本',
    note               VARCHAR(500)    NULL COMMENT 'FIELD-333 说明',
    created_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-334 创建时间',
    PRIMARY KEY (id),
    KEY idx_evidence_proposal (proposal_id),
    CONSTRAINT fk_evidence_proposal FOREIGN KEY (proposal_id) REFERENCES adjustment_proposal (id),
    CONSTRAINT fk_evidence_snapshot FOREIGN KEY (stat_snapshot_id) REFERENCES stat_snapshot (id),
    CONSTRAINT fk_evidence_version FOREIGN KEY (record_version_id) REFERENCES record_version (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-28 建议依据';

CREATE TABLE proposal_review (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-335 主键',
    proposal_id BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-336 建议',
    reviewer_id BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-337 评审人（逻辑引用 system_db.sys_user.id）',
    decision    ENUM('APPROVE','REJECT','OBSERVE') NOT NULL COMMENT 'FIELD-338 评审结论',
    comment     TEXT            NULL COMMENT 'FIELD-339 评审意见',
    reviewed_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-340 评审时间',
    round_no    TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT 'FIELD-341 评审轮次',
    PRIMARY KEY (id),
    KEY idx_review_proposal (proposal_id),
    CONSTRAINT fk_review_proposal FOREIGN KEY (proposal_id) REFERENCES adjustment_proposal (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-29 建议评审';

CREATE TABLE project_item (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-342 主键',
    proposal_id BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-343 所属建议',
    item_name   VARCHAR(200)    NOT NULL COMMENT 'FIELD-344 项目名称',
    description TEXT            NULL COMMENT 'FIELD-345 项目说明',
    deliverable VARCHAR(500)    NULL COMMENT 'FIELD-346 交付物',
    due_date    DATE            NULL COMMENT 'FIELD-347 截止时间',
    owner_id    BIGINT UNSIGNED NULL COMMENT 'FIELD-348 负责人（逻辑引用 system_db.sys_user.id）',
    status      ENUM('PLANNED','IN_PROGRESS','DONE','CANCELLED') NOT NULL DEFAULT 'PLANNED' COMMENT 'FIELD-349 状态',
    sort_no     SMALLINT UNSIGNED NOT NULL DEFAULT 1 COMMENT 'FIELD-350 排序',
    created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-351 创建时间',
    PRIMARY KEY (id),
    KEY idx_project_proposal (proposal_id),
    CONSTRAINT fk_project_proposal FOREIGN KEY (proposal_id) REFERENCES adjustment_proposal (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-30 配套项目清单';

CREATE TABLE region_dict (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-420 主键',
    city_name     VARCHAR(20)     NOT NULL COMMENT 'FIELD-421 城市名',
    province_name VARCHAR(20)     NOT NULL COMMENT 'FIELD-422 所属省/直辖市',
    city_code     VARCHAR(12)     NULL COMMENT 'FIELD-423 行政区划代码',
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-424 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_region_city (city_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-38 区域字典';

-- INV-08：同来源同文件摘要只允许入库一次（NULL 摘要不受限）。
ALTER TABLE import_batch
    ADD UNIQUE KEY uk_batch_source_hash (source_id, file_hash);

-- 数据集适配索引（INDEX-42/43，落在 TABLE-05）。
ALTER TABLE job_posting
    ADD KEY idx_posting_year_city (publish_year, region_city),
    ADD KEY idx_posting_type (posting_type, publish_date);
