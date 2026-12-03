-- 本地演示账号（仅开发使用，口令为 {plain} 标记，生产必须改为 BCrypt 并强制改密）。
-- 执行：docker exec industry-mysql sh -c "mysql -uroot -prootpw system_db < /tmp/seed-system.sql"

INSERT INTO sys_user (id, username, display_name, password_hash, dept, status) VALUES
  (1, 'admin',   '系统管理员', '{plain}admin123',   '信息中心',   'ACTIVE'),
  (2, 'auditor', '审计员',     '{plain}audit123',   '监察室',     'ACTIVE'),
  (3, 'teacher', '张老师',     '{plain}teach123',   '软件工程系', 'ACTIVE'),
  (4, 'analyst', '李分析',     '{plain}analyst123', '质量办',     'ACTIVE')
ON DUPLICATE KEY UPDATE display_name = VALUES(display_name), status = 'ACTIVE';

INSERT INTO sys_role (id, role_code, role_name, role_type, built_in, description) VALUES
  (1, 'SYSTEM_ADMIN', '系统管理员', 'SYSTEM_ADMIN', 1, '平台配置、用户与权限'),
  (2, 'SAFETY_ADMIN', '安全管理员', 'SAFETY_ADMIN', 1, '授权、复核与三员分立'),
  (3, 'AUDITOR',      '审计员',     'AUDITOR',      1, '只读全景与审计报表'),
  (4, 'MAJOR_LEAD',   '专业负责人', 'MAJOR_LEAD',   1, '课程体系与年度调整'),
  (5, 'TEACHER',      '教师',       'TEACHER',      1, '查询、导入与复核'),
  (6, 'DATA_ANALYST', '数据分析员', 'ANALYST',      1, '统计与预测分析')
ON DUPLICATE KEY UPDATE role_name = VALUES(role_name);

INSERT INTO sys_user_role (id, user_id, role_id, granted_by, status) VALUES
  (1, 1, 1, 1, 'ACTIVE'),
  (2, 2, 3, 1, 'ACTIVE'),
  (3, 3, 5, 1, 'ACTIVE'),
  (4, 4, 6, 1, 'ACTIVE')
ON DUPLICATE KEY UPDATE status = 'ACTIVE';

INSERT INTO sys_permission (id, perm_code, perm_name, module, action) VALUES
  (1, 'source_manage',    '数据源管理',   'data',       'WRITE'),
  (2, 'import_manage',    '批次导入',     'data',       'WRITE'),
  (3, 'masterdata_view',  '主数据查看',   'data',       'VIEW'),
  (4, 'stat_view',        '统计查看',     'analysis',   'VIEW'),
  (5, 'forecast_publish', '预测发布',     'forecast',   'WRITE'),
  (6, 'review_decide',    '复核决定',     'review',     'WRITE'),
  (7, 'audit_view',       '审计查看',     'audit',      'VIEW'),
  (8, 'audit_export',     '审计导出',     'audit',      'EXPORT')
ON DUPLICATE KEY UPDATE perm_name = VALUES(perm_name);

INSERT INTO sys_role_permission (role_id, perm_id, granted_by) VALUES
  (1, 1, 1), (1, 2, 1), (1, 3, 1), (1, 4, 1), (1, 5, 1), (1, 6, 1), (1, 7, 1), (1, 8, 1),
  (3, 3, 1), (3, 4, 1), (3, 7, 1), (3, 8, 1),
  (5, 3, 1), (5, 4, 1), (5, 6, 1),
  (6, 3, 1), (6, 4, 1), (6, 5, 1)
ON DUPLICATE KEY UPDATE granted_by = VALUES(granted_by);
