-- 新增「招聘需求趋势」口径（REQ-06）：统计 ACTIVE 招聘需求条数，按发布月份聚合。
-- 该口径不依赖 job_skill 人工复核，和技能热度/技能趋势分开成快照，不混用。
-- stat_result 增加 REGION 汇总对象：entity_id 固定 0，区域写在 region_code。
ALTER TABLE stat_snapshot
    MODIFY COLUMN metric_code ENUM('JOB_HEAT','SKILL_HEAT','SKILL_TREND','SKILL_ASSOC','COURSE_COVERAGE','POSTING_TREND')
        NOT NULL COMMENT 'FIELD-164 指标编码';

ALTER TABLE stat_result
    MODIFY COLUMN entity_type ENUM('JOB','SKILL','JOB_SKILL','REGION')
        NOT NULL COMMENT 'FIELD-176 统计对象类型';
