-- 预测模型目录 + 大模型分析落库（REQ-07 / AC-13）
-- 1) 让用户能从接口看到“有哪些模型、是否可用、样本门槛”；
-- 2) MiMo 分析文本随快照保留，保证 INV-03 的输入/方法/版本可追溯。

ALTER TABLE forecast_snapshot
    ADD COLUMN analysis_note TEXT NULL COMMENT '大模型分析文本（本地基线为空）' AFTER min_sample_note;

INSERT INTO forecast_model (model_code, model_name, version, algorithm, param_json, status, trained_at,
                            created_by, note)
VALUES ('LINEAR', '线性趋势基线', 'v1', '本地 OLS 线性趋势 + 残差区间',
        CAST('{"minSample":30}' AS JSON), 'ACTIVE', CURRENT_TIMESTAMP(3), 1,
        '本地计算，无需外部 API；样本≥30 期；输出数值、95% 区间与方法说明'),
       ('MIMO', 'MiMo 大模型分析', 'v1', 'MiMo API 结构化预测',
        CAST('{"minSample":12}' AS JSON), 'ACTIVE', CURRENT_TIMESTAMP(3), 1,
        '需配置 MIMO_API_KEY；样本≥12 期；输出数值、区间与大模型分析')
ON DUPLICATE KEY UPDATE model_name = VALUES(model_name),
                        algorithm = VALUES(algorithm),
                        note = VALUES(note),
                        status = 'ACTIVE';
