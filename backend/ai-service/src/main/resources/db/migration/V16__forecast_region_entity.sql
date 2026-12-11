-- 区域级人才需求预测：既有数据只有区域维度能提供 12+ 期月度序列，
-- 放开 forecast_input_series / forecast_result 的 entity_type，才能让 MIMO 模型
-- 在真实数据上可用；alert 表已经支持 REGION。
ALTER TABLE forecast_input_series
    MODIFY COLUMN entity_type ENUM('JOB','SKILL','REGION') NOT NULL;

ALTER TABLE forecast_result
    MODIFY COLUMN entity_type ENUM('JOB','SKILL','REGION') NOT NULL;
