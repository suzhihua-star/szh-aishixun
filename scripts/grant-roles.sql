-- 补充角色权限（幂等）：安全管理员负责复核与审计查看，专业负责人负责主数据与统计查看。
INSERT IGNORE INTO sys_role_permission (role_id, perm_id, granted_by)
SELECT r.id, p.id, 1
  FROM sys_role r
  JOIN sys_permission p
 WHERE (r.role_code = 'SAFETY_ADMIN'
        AND p.perm_code IN ('review_decide', 'masterdata_view', 'audit_view', 'audit_export'))
    OR (r.role_code = 'MAJOR_LEAD'
        AND p.perm_code IN ('masterdata_view', 'stat_view'));
