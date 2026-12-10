-- 岗位级抽取（无 posting_id）的统计口径修正（REQ-04 / AC-08）。
-- 原视图按 js.posting_id 关联岗位：AI 按岗位抽取时 posting_id 为空，通过复核后仍进不了统计。
-- 这里给岗位级技能要求补一个"代表招聘需求"（该岗位最早一条），让区域/时间窗口口径可复现；
-- posting 级抽取仍使用自己的 posting_id，不受影响。
CREATE OR REPLACE VIEW v_eligible_job_skill AS
SELECT js.id AS job_skill_id,
       js.job_id AS job_id,
       js.skill_id AS skill_id,
       COALESCE(js.posting_id,
                (SELECT MIN(jp2.id) FROM job_posting jp2 WHERE jp2.job_id = js.job_id)) AS posting_id
FROM job_skill js
JOIN job j ON j.id = js.job_id
JOIN enterprise e ON e.id = j.enterprise_id
WHERE js.stat_eligible = 1
  AND j.data_status = 'ACTIVE'
  AND e.data_status = 'ACTIVE'
  AND (js.posting_id IS NULL
       OR EXISTS (SELECT 1 FROM job_posting jp WHERE jp.id = js.posting_id AND jp.status = 'ACTIVE'));
