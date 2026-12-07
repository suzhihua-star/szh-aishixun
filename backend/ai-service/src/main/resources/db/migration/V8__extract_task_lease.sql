-- D-09：抽取任务租约化。
-- 目的：Worker 崩溃或实例重启后，RUNNING 任务不再永久卡死；租约过期可被回收重领。
-- 以数据库时间 NOW(3) 为准，避免多实例时钟偏差。
ALTER TABLE extract_task
    ADD COLUMN lease_until DATETIME(3) NULL COMMENT '租约到期时间，NULL 表示未领取',
    ADD COLUMN heartbeat_at DATETIME(3) NULL COMMENT '最近一次心跳时间',
    ADD COLUMN worker_id VARCHAR(64) NULL COMMENT '持有租约的 Worker 标识';

CREATE INDEX idx_task_lease ON extract_task (status, lease_until);
