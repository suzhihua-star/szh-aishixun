-- Implements: [T008][TABLE-31..36] system_db V5：用户、角色、权限、授权关系、审计日志（append-only）。
-- 审计日志不可改删由触发器保证（CONSTRAINT-28）；分表 audit_log_YYYY 结构同 audit_log（INV-02）。

CREATE TABLE sys_user (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-352 主键',
    username           VARCHAR(64)     NOT NULL COMMENT 'FIELD-353 登录名',
    display_name       VARCHAR(64)     NOT NULL COMMENT 'FIELD-354 姓名',
    password_hash      VARCHAR(255)    NOT NULL COMMENT 'FIELD-355 口令散列',
    email              VARCHAR(128)    NULL COMMENT 'FIELD-356 邮箱',
    phone              VARCHAR(32)     NULL COMMENT 'FIELD-357 手机号（展示掩码）',
    dept               VARCHAR(64)     NULL COMMENT 'FIELD-358 部门',
    status             ENUM('ACTIVE','LOCKED','DISABLED') NOT NULL DEFAULT 'ACTIVE' COMMENT 'FIELD-359 状态',
    last_login_at      DATETIME(3)     NULL COMMENT 'FIELD-360 最后登录',
    failed_login_count SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'FIELD-361 连续失败次数',
    created_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-362 创建时间',
    updated_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
                       COMMENT 'FIELD-363 更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-31 用户';

CREATE TABLE sys_role (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-364 主键',
    role_code   VARCHAR(32)     NOT NULL COMMENT 'FIELD-365 角色编码',
    role_name   VARCHAR(64)     NOT NULL COMMENT 'FIELD-366 角色名称',
    role_type   ENUM('SYSTEM_ADMIN','SAFETY_ADMIN','AUDITOR','MAJOR_LEAD','TEACHER','ANALYST') NOT NULL
                COMMENT 'FIELD-367 角色类型',
    built_in    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT 'FIELD-368 是否内置角色',
    description VARCHAR(255)    NULL COMMENT 'FIELD-369 说明',
    created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-370 创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-32 角色';

CREATE TABLE sys_permission (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-371 主键',
    perm_code   VARCHAR(64)     NOT NULL COMMENT 'FIELD-372 权限编码',
    perm_name   VARCHAR(100)    NOT NULL COMMENT 'FIELD-373 权限名称',
    module      VARCHAR(32)     NOT NULL COMMENT 'FIELD-374 所属模块',
    action      VARCHAR(32)     NOT NULL COMMENT 'FIELD-375 操作类型',
    description VARCHAR(255)    NULL COMMENT 'FIELD-376 说明',
    PRIMARY KEY (id),
    UNIQUE KEY uk_perm_code (perm_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-33 权限';

CREATE TABLE sys_user_role (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-377 主键',
    user_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-378 用户',
    role_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-379 角色',
    granted_by BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-380 授予人',
    granted_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-381 授予时间',
    status     ENUM('ACTIVE','REVOKED') NOT NULL DEFAULT 'ACTIVE' COMMENT 'FIELD-382 授予状态',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id),
    KEY idx_user_role_role (role_id),
    CONSTRAINT fk_user_role_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_user_role_role FOREIGN KEY (role_id) REFERENCES sys_role (id),
    CONSTRAINT fk_user_role_granted_by FOREIGN KEY (granted_by) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-34 用户角色';

CREATE TABLE sys_role_permission (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-383 主键',
    role_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-384 角色',
    perm_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-385 权限',
    granted_by BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-386 授予人',
    granted_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-387 授予时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_perm (role_id, perm_id),
    KEY idx_role_perm_perm (perm_id),
    CONSTRAINT fk_role_perm_role FOREIGN KEY (role_id) REFERENCES sys_role (id),
    CONSTRAINT fk_role_perm_perm FOREIGN KEY (perm_id) REFERENCES sys_permission (id),
    CONSTRAINT fk_role_perm_granted_by FOREIGN KEY (granted_by) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-35 角色权限';

CREATE TABLE audit_log (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-388 主键',
    event_time DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-389 事件时间',
    user_id    BIGINT UNSIGNED NULL COMMENT 'FIELD-390 操作人（系统事件为空）',
    username   VARCHAR(64)     NULL COMMENT 'FIELD-391 操作人登录名（冗余）',
    event_type ENUM('LOGIN','LOGOUT','LOGIN_FAIL','LOGIN_LOCKED','DATA_IMPORT','DATA_EXPORT','AI_EXTRACT','AI_REVIEW',
                    'FORECAST_PUBLISH','PROPOSAL_SUBMIT','PROPOSAL_REVIEW','PERM_GRANT','PERM_REVOKE',
                    'AUDIT_REPORT_EXPORT','OTHER') NOT NULL COMMENT 'FIELD-392 事件类型',
    object_type VARCHAR(32)    NULL COMMENT 'FIELD-393 对象类型',
    object_id   VARCHAR(64)    NULL COMMENT 'FIELD-394 对象标识',
    result      ENUM('SUCCESS','DENIED','FAILED') NOT NULL COMMENT 'FIELD-395 结果',
    ip          VARCHAR(45)    NULL COMMENT 'FIELD-396 来源 IP',
    user_agent  VARCHAR(255)   NULL COMMENT 'FIELD-397 客户端',
    detail      JSON           NULL COMMENT 'FIELD-398 事件详情',
    request_id  VARCHAR(64)    NULL COMMENT 'FIELD-399 请求追踪号',
    log_date    DATE           NOT NULL DEFAULT (CURRENT_DATE) COMMENT 'FIELD-400 分区键',
    PRIMARY KEY (id),
    KEY idx_audit_user_time (user_id, event_time),
    KEY idx_audit_event_time (event_type, event_time),
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-36 审计日志（append-only）';

CREATE TRIGGER trg_audit_log_no_update
    BEFORE UPDATE ON audit_log
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only: update denied';

CREATE TRIGGER trg_audit_log_no_delete
    BEFORE DELETE ON audit_log
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only: delete denied';
