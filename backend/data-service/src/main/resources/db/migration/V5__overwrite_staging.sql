-- 覆盖导入暂存（INV-10 / AC-25）：复核通过前原数据不变。
CREATE TABLE import_overwrite_staging (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'FIELD-425 主键',
    batch_id      BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-426 批次',
    posting_id    BIGINT UNSIGNED NOT NULL COMMENT 'FIELD-427 目标招聘需求',
    row_no        INT             NOT NULL COMMENT 'FIELD-428 原始行号',
    payload_json  LONGTEXT        NOT NULL COMMENT 'FIELD-429 待生效的新值',
    status        ENUM('PENDING','APPLIED','REJECTED') NOT NULL DEFAULT 'PENDING' COMMENT 'FIELD-430 暂存状态',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'FIELD-431 创建时间',
    applied_at    DATETIME        NULL COMMENT 'FIELD-432 生效时间',
    PRIMARY KEY (id),
    KEY idx_staging_batch_status (batch_id, status),
    CONSTRAINT fk_staging_batch FOREIGN KEY (batch_id) REFERENCES import_batch (id),
    CONSTRAINT fk_staging_posting FOREIGN KEY (posting_id) REFERENCES job_posting (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='覆盖导入暂存（复核前不生效）';
