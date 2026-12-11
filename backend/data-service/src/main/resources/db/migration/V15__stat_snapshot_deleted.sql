-- 快照逻辑删除：新增 DELETED 状态，保留 stat_result 与历史引用（INV-06）。
-- 物理删除会破坏“数值可回溯”和审计；页面只隐藏 DELETED，不删除数据。
ALTER TABLE stat_snapshot
    MODIFY COLUMN status ENUM('BUILDING', 'READY', 'FAILED', 'SUPERSEDED', 'DELETED')
    NOT NULL DEFAULT 'BUILDING';
