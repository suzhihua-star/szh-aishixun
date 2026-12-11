-- REQ-06：热度/趋势口径由「窗口末日单点」改为「按招聘发布月份多期」。
-- 旧口径快照不再与新快照混用：标记 SUPERSEDED 并保留数据，新快照的 caliber_note 以 CALIBER-2| 开头。
-- 之后由 StatService 在建快照时就地 SUPERSEDE 同指标/窗口/范围的旧口径 READY 快照。
UPDATE stat_snapshot
SET status = 'SUPERSEDED'
WHERE status = 'READY'
  AND metric_code IN ('SKILL_HEAT', 'SKILL_TREND')
  AND (caliber_note IS NULL OR caliber_note NOT LIKE 'CALIBER-2|%');
