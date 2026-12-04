-- 本地演示数据源（仅开发使用）：智联招聘 2024 公开岗位数据，岗位层面，不含个人信息。
-- 执行：docker exec industry-mysql sh -c "mysql -uroot -prootpw --default-character-set=utf8mb4 data_db < /tmp/seed-data.sql"

INSERT INTO data_source
  (source_code, source_name, source_type, authorized, authorization_doc, authorization_date,
   authorized_by, compliance_note, update_freq, status)
VALUES
  ('ZL2024', '智联招聘2024公开岗位数据', 'PLATFORM_PUBLIC', 1,
   'CnOpenData 公开数据集（教学研究用途）', CURRENT_DATE, 1,
   '仅保留岗位层面公开信息，不采集、不展示个人简历与联系方式；用于教学与研究分析。',
   'MANUAL', 'ACTIVE')
ON DUPLICATE KEY UPDATE
  source_name = VALUES(source_name),
  authorized = VALUES(authorized),
  authorization_doc = VALUES(authorization_doc),
  authorization_date = VALUES(authorization_date),
  compliance_note = VALUES(compliance_note),
  status = 'ACTIVE';
