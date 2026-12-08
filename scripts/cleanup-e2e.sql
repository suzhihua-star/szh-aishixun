-- 娓呯悊娴忚鍣?E2E 璺戝嚭鏉ョ殑婕旂ず鏁版嵁锛堜紒涓氬悕 E2E* / 鎵规鏂囦欢鍚?e2e-*锛夈€?-- 鍙湪鏈湴婕旂ず搴撴墽琛岋紱绾夸笂搴撲笉瑕佽窇銆?SET FOREIGN_KEY_CHECKS = 0;
USE data_db;

DROP TEMPORARY TABLE IF EXISTS tmp_e2e_enterprises;
DROP TEMPORARY TABLE IF EXISTS tmp_e2e_jobs;
DROP TEMPORARY TABLE IF EXISTS tmp_e2e_postings;
DROP TEMPORARY TABLE IF EXISTS tmp_e2e_batches;

CREATE TEMPORARY TABLE tmp_e2e_enterprises AS
SELECT id FROM data_db.enterprise WHERE enterprise_name LIKE 'E2E%';

CREATE TEMPORARY TABLE tmp_e2e_jobs AS
SELECT j.id FROM data_db.job j JOIN tmp_e2e_enterprises t ON t.id = j.enterprise_id;

CREATE TEMPORARY TABLE tmp_e2e_postings AS
SELECT p.id FROM data_db.job_posting p JOIN tmp_e2e_jobs t ON t.id = p.job_id;

CREATE TEMPORARY TABLE tmp_e2e_batches AS
SELECT id FROM data_db.import_batch WHERE file_name LIKE 'e2e%';

DELETE FROM data_db.job_skill
 WHERE job_id IN (SELECT id FROM tmp_e2e_jobs);

DELETE FROM data_db.record_version
 WHERE (entity_type = 'POSTING' AND entity_id IN (SELECT id FROM tmp_e2e_postings))
    OR (entity_type = 'JOB' AND entity_id IN (SELECT id FROM tmp_e2e_jobs))
    OR (entity_type = 'ENTERPRISE' AND entity_id IN (SELECT id FROM tmp_e2e_enterprises));

DELETE FROM data_db.job_posting WHERE id IN (SELECT id FROM tmp_e2e_postings);
DELETE FROM data_db.job WHERE id IN (SELECT id FROM tmp_e2e_jobs);
DELETE FROM data_db.enterprise WHERE id IN (SELECT id FROM tmp_e2e_enterprises);
DELETE FROM data_db.import_batch WHERE id IN (SELECT id FROM tmp_e2e_batches);

SET FOREIGN_KEY_CHECKS = 1;

SELECT 'postings' AS k, COUNT(*) AS v FROM data_db.job_posting
UNION ALL SELECT 'enterprises', COUNT(*) FROM data_db.enterprise
UNION ALL SELECT 'jobs', COUNT(*) FROM data_db.job
UNION ALL SELECT 'batches', COUNT(*) FROM data_db.import_batch
UNION ALL SELECT 'cities', COUNT(DISTINCT region_city) FROM data_db.job_posting;

