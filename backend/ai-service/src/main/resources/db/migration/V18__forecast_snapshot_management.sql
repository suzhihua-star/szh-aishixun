-- 快照管理（2026-12）：列表要能按维度/状态筛选、人工备注与逻辑删除。
-- INV-06 要求版本留存：删除只把状态置 DELETED，并让结果 INVALID、预警 CLOSED，
-- 不物理删 forecast_snapshot / forecast_input_series，历史仍可追溯。
ALTER TABLE forecast_snapshot
    MODIFY COLUMN status ENUM('BUILT','FROZEN','DELETED') NOT NULL DEFAULT 'BUILT' COMMENT 'FIELD-204 快照状态',
    ADD COLUMN label VARCHAR(120) NULL COMMENT '人工备注名' AFTER horizon_years,
    ADD COLUMN deleted_by BIGINT NULL COMMENT '删除人' AFTER created_by,
    ADD COLUMN deleted_at DATETIME(3) NULL COMMENT '删除时间' AFTER deleted_by;
