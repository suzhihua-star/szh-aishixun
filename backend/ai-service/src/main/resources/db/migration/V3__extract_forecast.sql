-- Implements: [T006][TABLE-11..12][TABLE-15..20] ai_db V3：抽取任务/结果、预测模型/快照/序列/结果/预警/评估。
-- 跨 schema 列（data_db.job / job_posting / skill / stat_snapshot、system_db.sys_user）只做逻辑引用，不建外键。

CREATE TABLE extract_task (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-135 主键',
    task_no         VARCHAR(40)     NOT NULL COMMENT 'FIELD-136 任务号',
    task_type       ENUM('SKILL_EXTRACT','TAG_MERGE','STAT_BUILD','FORECAST','REPORT') NOT NULL DEFAULT 'SKILL_EXTRACT'
                    COMMENT 'FIELD-137 任务类型',
    target_scope    JSON            NOT NULL COMMENT 'FIELD-138 目标范围',
    model_version   VARCHAR(64)     NULL COMMENT 'FIELD-139 模型版本',
    status          ENUM('QUEUED','RUNNING','SUCCEEDED','FAILED','CANCELLED') NOT NULL DEFAULT 'QUEUED'
                    COMMENT 'FIELD-140 任务状态',
    total_count     INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-141 总条数',
    processed_count INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-142 已处理条数',
    failed_count    INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-143 失败条数',
    error_message   VARCHAR(1000)   NULL COMMENT 'FIELD-144 失败原因',
    operator_id     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-145 发起人（逻辑引用 system_db.sys_user.id）',
    started_at      DATETIME(3)     NULL COMMENT 'FIELD-146 开始时间',
    finished_at     DATETIME(3)     NULL COMMENT 'FIELD-147 结束时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_task_status_type (status, task_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-11 AI 抽取任务';

CREATE TABLE extract_result (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-148 主键',
    task_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-149 所属任务',
    job_id        BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-150 岗位（逻辑引用 data_db.job.id）',
    posting_id    BIGINT UNSIGNED NULL COMMENT 'FIELD-151 招聘需求（逻辑引用 data_db.job_posting.id）',
    candidate_text VARCHAR(200)   NOT NULL COMMENT 'FIELD-152 原文片段',
    skill_id      BIGINT UNSIGNED NULL COMMENT 'FIELD-153 归并后的技能（逻辑引用 data_db.skill.id）',
    candidate_type ENUM('TECH','TOOL','ENGINEERING','DOMAIN','GENERAL') NULL COMMENT 'FIELD-154 候选类型',
    confidence    DECIMAL(4, 3)   NULL COMMENT 'FIELD-155 置信度',
    field_risk    ENUM('KEY','LOW') NOT NULL DEFAULT 'KEY' COMMENT 'FIELD-156 关键/低风险字段',
    review_status ENUM('PENDING','APPROVED','REJECTED','AUTO_APPROVED') NOT NULL DEFAULT 'PENDING'
                  COMMENT 'FIELD-157 复核状态',
    review_note   VARCHAR(255)    NULL COMMENT 'FIELD-158 复核说明',
    model_version VARCHAR(64)     NOT NULL COMMENT 'FIELD-159 抽取模型版本',
    reviewed_by   BIGINT UNSIGNED NULL COMMENT 'FIELD-160 复核人（逻辑引用 system_db.sys_user.id）',
    reviewed_at   DATETIME(3)     NULL COMMENT 'FIELD-161 复核时间',
    PRIMARY KEY (id),
    KEY idx_extract_review (review_status, field_risk),
    KEY idx_extract_task (task_id),
    CONSTRAINT fk_extract_task FOREIGN KEY (task_id) REFERENCES extract_task (id),
    CONSTRAINT ck_extract_confidence CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-12 抽取结果';

CREATE TABLE forecast_model (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-183 主键',
    model_code  VARCHAR(40)     NOT NULL COMMENT 'FIELD-184 模型编码',
    model_name  VARCHAR(100)    NOT NULL COMMENT 'FIELD-185 模型名称',
    version     VARCHAR(32)     NOT NULL COMMENT 'FIELD-186 版本号',
    algorithm   VARCHAR(100)    NOT NULL COMMENT 'FIELD-187 算法说明',
    param_json  JSON            NULL COMMENT 'FIELD-188 超参数',
    eval_metric JSON            NULL COMMENT 'FIELD-189 评估指标',
    status      ENUM('TRAINING','ACTIVE','RETIRED','FAILED') NOT NULL DEFAULT 'TRAINING' COMMENT 'FIELD-190 状态',
    trained_at  DATETIME(3)     NULL COMMENT 'FIELD-191 训练完成时间',
    created_by  BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-192 创建人（逻辑引用 system_db.sys_user.id）',
    created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-193 创建时间',
    note        VARCHAR(500)    NULL COMMENT 'FIELD-194 适用条件与局限',
    PRIMARY KEY (id),
    UNIQUE KEY uk_model_code_version (model_code, version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-15 预测模型版本';

CREATE TABLE forecast_snapshot (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-195 主键',
    snapshot_no     VARCHAR(40)     NOT NULL COMMENT 'FIELD-196 快照号',
    model_id        BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-197 模型版本',
    scope           JSON            NOT NULL COMMENT 'FIELD-198 预测范围',
    horizon_years   TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT 'FIELD-199 预测年数（1-2）',
    data_cutoff_date DATE           NOT NULL COMMENT 'FIELD-200 数据截止日',
    source_batch_ids JSON           NOT NULL COMMENT 'FIELD-201 参与批次',
    row_count       INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT 'FIELD-202 序列条数',
    snapshot_hash   CHAR(64)        NOT NULL COMMENT 'FIELD-203 快照内容摘要',
    status          ENUM('BUILT','FROZEN') NOT NULL DEFAULT 'BUILT' COMMENT 'FIELD-204 快照状态',
    created_by      BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-205 创建人（逻辑引用 system_db.sys_user.id）',
    created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-206 创建时间',
    min_sample_note VARCHAR(255)    NULL COMMENT 'FIELD-207 最低样本量说明',
    PRIMARY KEY (id),
    UNIQUE KEY uk_forecast_snapshot_no (snapshot_no),
    CONSTRAINT fk_forecast_snapshot_model FOREIGN KEY (model_id) REFERENCES forecast_model (id),
    CONSTRAINT ck_forecast_years CHECK (horizon_years BETWEEN 1 AND 2)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-16 预测输入快照';

CREATE TABLE forecast_input_series (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-208 主键',
    snapshot_id     BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-209 输入快照',
    entity_type     ENUM('JOB','SKILL') NOT NULL COMMENT 'FIELD-210 预测对象类型',
    entity_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-211 对象主键',
    region_code     VARCHAR(20)     NOT NULL COMMENT 'FIELD-212 区域',
    period          DATE            NOT NULL COMMENT 'FIELD-213 周期',
    metric_value    DECIMAL(18, 4)  NOT NULL COMMENT 'FIELD-214 指标值',
    source_batch_ids JSON           NULL COMMENT 'FIELD-215 该序列涉及的批次',
    PRIMARY KEY (id),
    KEY idx_forecast_series (snapshot_id, entity_type, entity_id),
    CONSTRAINT fk_series_snapshot FOREIGN KEY (snapshot_id) REFERENCES forecast_snapshot (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-17 预测输入序列';

CREATE TABLE forecast_result (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-216 主键',
    snapshot_id       BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-217 输入快照',
    entity_type       ENUM('JOB','SKILL') NOT NULL COMMENT 'FIELD-218 对象类型',
    entity_id         BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-219 对象主键',
    region_code       VARCHAR(20)     NOT NULL COMMENT 'FIELD-220 区域',
    forecast_year     SMALLINT UNSIGNED NOT NULL COMMENT 'FIELD-221 预测年度',
    value             DECIMAL(18, 4)  NULL COMMENT 'FIELD-222 预测值',
    lower_bound       DECIMAL(18, 4)  NULL COMMENT 'FIELD-223 区间下界',
    upper_bound       DECIMAL(18, 4)  NULL COMMENT 'FIELD-224 区间上界',
    method_note       VARCHAR(500)    NOT NULL COMMENT 'FIELD-225 方法说明',
    status            ENUM('DRAFT','PUBLISHED','INVALID') NOT NULL DEFAULT 'DRAFT' COMMENT 'FIELD-226 状态',
    published_by      BIGINT UNSIGNED NULL COMMENT 'FIELD-227 发布人（逻辑引用 system_db.sys_user.id）',
    published_at      DATETIME(3)     NULL COMMENT 'FIELD-228 发布时间',
    recompute_value   DECIMAL(18, 4)  NULL COMMENT 'FIELD-229 复算值',
    recompute_diff    DECIMAL(12, 6)  NULL COMMENT 'FIELD-230 复算差异',
    insufficient_flag TINYINT(1)      NOT NULL DEFAULT 0 COMMENT 'FIELD-231 样本不足标记',
    PRIMARY KEY (id),
    UNIQUE KEY uk_forecast_result (snapshot_id, entity_type, entity_id, region_code, forecast_year),
    KEY idx_forecast_published (status, published_at),
    CONSTRAINT fk_forecast_result_snapshot FOREIGN KEY (snapshot_id) REFERENCES forecast_snapshot (id),
    CONSTRAINT ck_forecast_interval CHECK (value IS NULL
        OR (lower_bound <= value AND value <= upper_bound))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-18 预测结果';

CREATE TABLE alert (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-232 主键',
    alert_type         ENUM('SKILL_SURGE','SKILL_DECLINE','JOB_DEMAND_RISE','JOB_DEMAND_FALL','DATA_GAP','MODEL_DRIFT')
                       NOT NULL COMMENT 'FIELD-233 预警类型',
    entity_type        ENUM('JOB','SKILL','REGION') NOT NULL COMMENT 'FIELD-234 对象类型',
    entity_id          BIGINT UNSIGNED NULL COMMENT 'FIELD-235 对象主键',
    region_code        VARCHAR(20)     NULL COMMENT 'FIELD-236 区域',
    direction          ENUM('UP','DOWN') NOT NULL COMMENT 'FIELD-237 变化方向',
    magnitude          DECIMAL(10, 4)  NOT NULL COMMENT 'FIELD-238 变化幅度',
    threshold_json     JSON            NOT NULL COMMENT 'FIELD-239 触发阈值',
    basis              TEXT            NOT NULL COMMENT 'FIELD-240 判断依据',
    stat_snapshot_id   BIGINT UNSIGNED NULL COMMENT 'FIELD-241 依据统计快照（逻辑引用 data_db.stat_snapshot.id）',
    forecast_result_id BIGINT UNSIGNED NULL COMMENT 'FIELD-242 依据预测结果',
    status             ENUM('OPEN','ACKED','CLOSED','FALSE_POSITIVE') NOT NULL DEFAULT 'OPEN' COMMENT 'FIELD-243 处理状态',
    closed_by          BIGINT UNSIGNED NULL COMMENT 'FIELD-244 关闭人（逻辑引用 system_db.sys_user.id）',
    closed_at          DATETIME(3)     NULL COMMENT 'FIELD-245 关闭时间',
    close_reason       VARCHAR(255)    NULL COMMENT 'FIELD-246 关闭原因',
    PRIMARY KEY (id),
    KEY idx_alert_status (status, alert_type),
    CONSTRAINT fk_alert_forecast FOREIGN KEY (forecast_result_id) REFERENCES forecast_result (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-19 预警';

CREATE TABLE forecast_eval (
    id                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-247 主键',
    model_id              BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-248 模型版本',
    snapshot_id           BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-249 输入快照',
    eval_method           VARCHAR(64)     NOT NULL COMMENT 'FIELD-250 评估方法',
    mae                   DECIMAL(12, 6)  NULL COMMENT 'FIELD-251 MAE',
    mape                  DECIMAL(12, 6)  NULL COMMENT 'FIELD-252 MAPE',
    rmse                  DECIMAL(12, 6)  NULL COMMENT 'FIELD-253 RMSE',
    backtest_scope        JSON            NULL COMMENT 'FIELD-254 回测范围',
    diff_from_published   DECIMAL(12, 6)  NULL COMMENT 'FIELD-255 与已发布结果的差异',
    evaluated_at          DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-256 评估时间',
    evaluated_by          BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-257 评估人（逻辑引用 system_db.sys_user.id）',
    PRIMARY KEY (id),
    KEY idx_eval_model (model_id, snapshot_id),
    CONSTRAINT fk_eval_model FOREIGN KEY (model_id) REFERENCES forecast_model (id),
    CONSTRAINT fk_eval_snapshot FOREIGN KEY (snapshot_id) REFERENCES forecast_snapshot (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-20 模型评估';
