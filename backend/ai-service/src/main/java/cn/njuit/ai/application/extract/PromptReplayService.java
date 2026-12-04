package cn.njuit.ai.application.extract;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 按「提示词版本 + 模型版本 + 输入指纹」重放抽取结果（AC-26）。
 *
 * <p>重放读取的是当时落库的结果行，不再次调用模型；换提示词版本后旧版本的结果仍可原样复现。
 *
 * <p>实现来源：T074。
 */
@Service
public class PromptReplayService {

    private final JdbcTemplate jdbcTemplate;

    public PromptReplayService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<ReplayRow> replay(String promptVersion, String modelVersion, String inputHash) {
        if (promptVersion == null || promptVersion.trim().isEmpty()) {
            throw new IllegalArgumentException("PROMPT_VERSION_REQUIRED：重放必须指定提示词版本（AC-26）");
        }
        if (inputHash == null || inputHash.trim().isEmpty()) {
            throw new IllegalArgumentException("INPUT_HASH_REQUIRED：重放必须指定输入指纹（AC-26）");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, candidate_text, confidence, review_status, prompt_version, model_version"
                        + " FROM extract_result WHERE prompt_version = ? AND model_version = ? AND input_hash = ?"
                        + " ORDER BY id",
                promptVersion.trim(), modelVersion, inputHash.trim());
        List<ReplayRow> result = new ArrayList<ReplayRow>(rows.size());
        for (Map<String, Object> row : rows) {
            result.add(new ReplayRow(
                    ((Number) row.get("id")).longValue(),
                    String.valueOf(row.get("candidate_text")),
                    row.get("confidence") == null ? null : ((Number) row.get("confidence")).doubleValue(),
                    String.valueOf(row.get("review_status")),
                    String.valueOf(row.get("prompt_version")),
                    String.valueOf(row.get("model_version"))));
        }
        return result;
    }

    /** 一次调用落库的一条候选结果。 */
    public static class ReplayRow {
        private final long id;
        private final String candidateText;
        private final Double confidence;
        private final String reviewStatus;
        private final String promptVersion;
        private final String modelVersion;

        ReplayRow(long id, String candidateText, Double confidence, String reviewStatus,
                  String promptVersion, String modelVersion) {
            this.id = id;
            this.candidateText = candidateText;
            this.confidence = confidence;
            this.reviewStatus = reviewStatus;
            this.promptVersion = promptVersion;
            this.modelVersion = modelVersion;
        }

        public long getId() {
            return id;
        }

        public String getCandidateText() {
            return candidateText;
        }

        public Double getConfidence() {
            return confidence;
        }

        public String getReviewStatus() {
            return reviewStatus;
        }

        public String getPromptVersion() {
            return promptVersion;
        }

        public String getModelVersion() {
            return modelVersion;
        }
    }
}
