-- 岗位级技能按"该岗位的全部招聘需求"归集（REQ-04 / AC-08）。
-- 一个岗位可对应多条招聘需求、跨多个城市；V8 只挑 MIN(posting) 会把南京等城市漏掉。
-- 视图只负责"哪些技能要求可统计"，区域归属交给聚合 SQL 按 jp.job_id 关联解析。
CREATE OR REPLACE VIEW v_eligible_job_skill AS
SELECT js.id AS job_skill_id,
       js.job_id AS job_id,
       js.skill_id AS skill_id,
       js.posting_id AS posting_id
FROM job_skill js
JOIN job j ON j.id = js.job_id
JOIN enterprise e ON e.id = j.enterprise_id
WHERE js.stat_eligible = 1
  AND j.data_status = 'ACTIVE'
  AND e.data_status = 'ACTIVE'
  AND (js.posting_id IS NULL
       OR EXISTS (SELECT 1 FROM job_posting jp WHERE jp.id = js.posting_id AND jp.status = 'ACTIVE'));
