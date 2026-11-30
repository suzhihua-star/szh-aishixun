-- Implements: [T008][TABLE-37] system_db V6：复核单（覆盖导入/权限变更的二次复核）。
-- INV-10、AC-25：发起人不得自审（ck_review_not_self）；通过后由调用方服务在自己的事务内生效。

CREATE TABLE review_request (
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-401 主键',
    review_no    VARCHAR(40)     NOT NULL COMMENT 'FIELD-402 复核单号',
    review_type  ENUM('OVERWRITE_IMPORT','PERM_CHANGE') NOT NULL COMMENT 'FIELD-403 复核类型',
    object_type  VARCHAR(32)     NOT NULL COMMENT 'FIELD-404 对象类型（IMPORT_BATCH / SYS_USER）',
    object_id    VARCHAR(64)     NOT NULL COMMENT 'FIELD-405 对象标识',
    requested_by BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-406 发起人',
    reviewed_by  BIGINT UNSIGNED NULL COMMENT 'FIELD-407 复核人（安全管理员）',
    status       ENUM('PENDING','APPROVED','REJECTED','APPLIED') NOT NULL DEFAULT 'PENDING' COMMENT 'FIELD-408 复核状态',
    reason       VARCHAR(255)    NULL COMMENT 'FIELD-409 结论说明',
    created_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT 'FIELD-410 发起时间',
    reviewed_at  DATETIME(3)     NULL COMMENT 'FIELD-411 复核时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_no (review_no),
    KEY idx_review_status (status, created_at),
    CONSTRAINT fk_review_requested_by FOREIGN KEY (requested_by) REFERENCES sys_user (id),
    CONSTRAINT fk_review_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES sys_user (id),
    CONSTRAINT ck_review_not_self CHECK (reviewed_by IS NULL OR reviewed_by <> requested_by)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'TABLE-37 复核单';
