-- 年度建议演示数据（T056 演示用，可重复执行）
SET NAMES utf8mb4;

-- 依据链要求存在 READY 统计快照：先落一个演示快照
INSERT IGNORE INTO data_db.stat_snapshot
    (snapshot_no, metric_code, scope, window_start, window_end, caliber_note,
     source_batch_ids, status, built_at, operator_id)
SELECT 'SEED-STAT-2024', 'SKILL_HEAT', JSON_OBJECT('province', '江苏'),
       '2024-01-01', '2024-12-31',
       '演示快照：按「技能」统计可统计招聘需求数（stat_eligible=1），可回溯到参与批次。',
       JSON_ARRAY(b.id), 'READY', NOW(3), 1
FROM (SELECT id FROM data_db.import_batch ORDER BY id DESC LIMIT 1) b;

INSERT IGNORE INTO data_db.adjustment_proposal
    (proposal_no, academic_year, proposal_type, title, content, affected_major,
     rationale, evidence_status, review_status, proposer_id)
VALUES
    ('SEED-PROP-01', '2026-2027', 'ADD_COURSE', '增设《云原生与容器化实践》',
     '在软件工程专业大三上学期增设 2 学分选修课，覆盖容器、编排与发布流水线。',
     'SOFTWARE_ENG', '招聘需求中容器与 K8s 相关技能占比连续两个窗口上升。', 'SUFFICIENT', 'SUBMITTED', 1),
    ('SEED-PROP-02', '2026-2027', 'ADJUST_CONTENT', '《数据库原理》补充事务与锁',
     '在现有课程中增加「事务隔离级别与并发控制」实验 4 学时，弥补缺口知识点。',
     'SOFTWARE_ENG', '岗位技能需要「事务与锁」而课程覆盖为空（KP-05 缺口）。', 'SUFFICIENT', 'DRAFT', 1),
    ('SEED-PROP-03', '2026-2027', 'ADD_PROJECT', '新增「订单服务幂等改造」综合项目',
     '以订单服务为背景，完成去重键设计、唯一索引与并发导入的端到端改造。',
     'SOFTWARE_ENG', '案例资源已覆盖该知识点，可作为课程设计项目。', 'SUFFICIENT', 'DRAFT', 1),
    ('SEED-PROP-04', '2026-2027', 'ADJUST_DIRECTION', 'AI 协同开发方向增加提示词工程模块',
     '在 AI 协同开发方向的课程模块中加入提示词版本管理与输出契约校验。',
     'SOFTWARE_ENG', 'AI 协同岗位对提示词资产与结构化输出的要求增加。', 'SUFFICIENT', 'DRAFT', 1);

-- 每条建议两条依据：统计快照 + 数据版本说明
INSERT INTO data_db.proposal_evidence (proposal_id, evidence_type, stat_snapshot_id, note)
SELECT p.id, 'STAT', s.id, '技能热度与占比来自该快照'
FROM data_db.adjustment_proposal p
JOIN data_db.stat_snapshot s ON s.snapshot_no = 'SEED-STAT-2024'
WHERE p.proposal_no LIKE 'SEED-PROP-%'
  AND NOT EXISTS (SELECT 1 FROM data_db.proposal_evidence e
                  WHERE e.proposal_id = p.id AND e.evidence_type = 'STAT');

INSERT INTO data_db.proposal_evidence (proposal_id, evidence_type, note)
SELECT p.id, 'DATA', '缺口与案例来自课程覆盖查询与案例资源库'
FROM data_db.adjustment_proposal p
WHERE p.proposal_no LIKE 'SEED-PROP-%'
  AND NOT EXISTS (SELECT 1 FROM data_db.proposal_evidence e
                  WHERE e.proposal_id = p.id AND e.evidence_type = 'DATA');

-- ADD_PROJECT 建议的配套项目清单
INSERT INTO data_db.project_item (proposal_id, item_name, description, deliverable, status, sort_no)
SELECT p.id, '订单服务幂等改造', '去重键 + 唯一索引 + 并发导入回归', '代码与测试报告', 'PLANNED', 1
FROM data_db.adjustment_proposal p
WHERE p.proposal_no = 'SEED-PROP-03'
  AND NOT EXISTS (SELECT 1 FROM data_db.project_item i WHERE i.proposal_id = p.id);
