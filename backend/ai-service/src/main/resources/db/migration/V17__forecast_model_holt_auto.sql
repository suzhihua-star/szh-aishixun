-- 预测模型扩容（REQ-07 / REQ-09）：Holt 阻尼趋势 + 回测自动选型
-- 目的：在「线性基线」之外提供非线性趋势与自动选型，且把回测误差写回模型目录，
-- 让「持续评估优化」有可比较的模型版本，而不是只停留在一次训练。

INSERT INTO forecast_model (model_code, model_name, version, algorithm, param_json, status, trained_at,
                            created_by, note)
VALUES ('HOLT', 'Holt 阻尼趋势', 'v1',
        '本地 Holt 阻尼趋势：alpha/beta/phi 网格搜索，最小化 SSE',
        CAST('{"minSample":30,"alpha":[0.2,0.4,0.6,0.8],"beta":[0.05,0.15,0.3],"phi":[0.85,0.95,1.0]}' AS JSON),
        'ACTIVE', CURRENT_TIMESTAMP(3), 1,
        '适合有趋势但会收敛的序列；样本≥30 期；与线性模型共享回测口径'),
       ('AUTO', '回测自动选型', 'v1',
        'LINEAR 与 HOLT 分别留出回测，按 MAPE（并列比 MAE）自动选型',
        CAST('{"minSample":30,"candidates":["LINEAR","HOLT"],"holdout":"n>=24:6,n>=14:4,else:2"}' AS JSON),
        'ACTIVE', CURRENT_TIMESTAMP(3), 1,
        '每次训练自动选择误差更小的本地模型，并把选型结果写入方法说明')
ON DUPLICATE KEY UPDATE model_name = VALUES(model_name),
                        algorithm = VALUES(algorithm),
                        param_json = VALUES(param_json),
                        note = VALUES(note),
                        status = 'ACTIVE';
