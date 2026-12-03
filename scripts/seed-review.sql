-- 演示用：一条待安全管理员复核的覆盖导入申请（幂等）
SET NAMES utf8mb4;
INSERT INTO review_request (review_no, review_type, object_type, object_id, requested_by, status, reason)
VALUES ('RV-DEMO-0001', 'OVERWRITE_IMPORT', 'IMPORT_BATCH', '1', 3, 'PENDING', '演示：覆盖导入待安全管理员复核')
ON DUPLICATE KEY UPDATE status = 'PENDING', reviewed_by = NULL, reason = VALUES(reason);
SELECT id, review_no, status FROM review_request;
