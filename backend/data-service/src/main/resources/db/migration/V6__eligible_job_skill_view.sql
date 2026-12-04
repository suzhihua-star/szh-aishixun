-- 可统计技能要求的唯一口径（INV-09 / AC-24）。
-- 需求、岗位或企业任一处于非 ACTIVE（隔离、待补全、合并、删除、关闭），该技能要求不进入统计与预测。
-- 统计与预测都从这里取数，避免两处各写一份过滤条件。
CREATE OR REPLACE VIEW v_eligible_job_skill AS
SELECT js.id          AS job_skill_id,
       js.job_id      AS job_id,
       js.skill_id    AS skill_id,
       js.posting_id  AS posting_id
FROM job_skill js
JOIN job_posting jp ON jp.id = js.posting_id
JOIN job j ON j.id = jp.job_id
JOIN enterprise e ON e.id = j.enterprise_id
WHERE js.stat_eligible = 1
  AND jp.status = 'ACTIVE'
  AND j.data_status = 'ACTIVE'
  AND e.data_status = 'ACTIVE';
