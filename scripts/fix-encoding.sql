-- 修复早期种子按 latin1 导入造成的双重编码（仅匹配含 Latin-1 混入字符的单元格）。
UPDATE system_db.sys_user
   SET dept = CONVERT(BINARY(CONVERT(dept USING latin1)) USING utf8mb4)
 WHERE dept REGEXP '[ÃÂåçæèé]';

UPDATE system_db.sys_role
   SET description = CONVERT(BINARY(CONVERT(description USING latin1)) USING utf8mb4)
 WHERE description REGEXP '[ÃÂåçæèé]';

UPDATE system_db.sys_permission
   SET perm_name = CONVERT(BINARY(CONVERT(perm_name USING latin1)) USING utf8mb4)
 WHERE perm_name REGEXP '[ÃÂåçæèé]';

UPDATE system_db.sys_permission
   SET description = CONVERT(BINARY(CONVERT(description USING latin1)) USING utf8mb4)
 WHERE description REGEXP '[ÃÂåçæèé]';
