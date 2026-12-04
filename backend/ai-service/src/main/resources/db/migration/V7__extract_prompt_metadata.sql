-- 抽取结果的可重放元数据（AC-26 / INV-04）：
-- 同一 prompt_version + model_version + input_hash 可复现同一次调用；换版本后旧结果仍按旧版本重放。
ALTER TABLE extract_result
    ADD COLUMN prompt_version VARCHAR(40) NOT NULL DEFAULT 'job-skill-extract@1.0.0'
        COMMENT 'FIELD-433 提示词版本（只存版本引用，正文在 docs/prompts）' AFTER model_version,
    ADD COLUMN input_hash CHAR(64) NULL
        COMMENT 'FIELD-434 输入指纹（岗位文本 + 提示词版本 + 模型版本的 SHA-256）' AFTER prompt_version;

CREATE INDEX idx_extract_replay ON extract_result (prompt_version, model_version, input_hash);
