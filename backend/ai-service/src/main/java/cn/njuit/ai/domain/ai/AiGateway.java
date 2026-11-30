package cn.njuit.ai.domain.ai;

import java.util.List;

/**
 * 大模型能力端口：ai-service 只依赖该接口，具体供应商由适配器实现（ARCH-D5）。
 *
 * <p>实现来源：T030。
 */
public interface AiGateway {

    /**
     * 对一段岗位描述做技能抽取。
     *
     * @param request 任务、文本与模型版本
     * @return 候选技能与模型版本
     * @throws GatewayUnavailableException 网关超时、5xx 或返回不可解析时的统一异常
     */
    ExtractionResponse extract(ExtractionRequest request);

    /** 网关不可用：调用方不得写入任何抽取结果（RSK-03）。 */
    class GatewayUnavailableException extends RuntimeException {
        public GatewayUnavailableException(String message) {
            super(message);
        }

        public GatewayUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** 抽取请求。 */
    class ExtractionRequest {
        private final long jobId;
        private final String jobText;
        private final String modelVersion;
        private final String traceId;

        public ExtractionRequest(long jobId, String jobText, String modelVersion, String traceId) {
            this.jobId = jobId;
            this.jobText = jobText;
            this.modelVersion = modelVersion;
            this.traceId = traceId;
        }

        public long getJobId() {
            return jobId;
        }

        public String getJobText() {
            return jobText;
        }

        public String getModelVersion() {
            return modelVersion;
        }

        public String getTraceId() {
            return traceId;
        }
    }

    /** 抽取到的单个候选技能。 */
    class ExtractedCandidate {
        private final String text;
        private final String candidateType;
        private final double confidence;

        public ExtractedCandidate(String text, String candidateType, double confidence) {
            this.text = text;
            this.candidateType = candidateType;
            this.confidence = confidence;
        }

        public String getText() {
            return text;
        }

        public String getCandidateType() {
            return candidateType;
        }

        public double getConfidence() {
            return confidence;
        }
    }

    /** 抽取响应。 */
    class ExtractionResponse {
        private final List<ExtractedCandidate> candidates;
        private final String modelVersion;

        public ExtractionResponse(List<ExtractedCandidate> candidates, String modelVersion) {
            this.candidates = candidates;
            this.modelVersion = modelVersion;
        }

        public List<ExtractedCandidate> getCandidates() {
            return candidates;
        }

        public String getModelVersion() {
            return modelVersion;
        }
    }
}
