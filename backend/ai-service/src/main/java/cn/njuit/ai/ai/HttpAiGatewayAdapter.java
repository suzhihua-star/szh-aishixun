package cn.njuit.ai.ai;

import cn.njuit.ai.domain.ai.AiGateway;
import cn.njuit.common.web.TraceId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AiGateway 的 HTTP 适配器：超时 + 仅重试一次，失败统一转 GatewayUnavailableException。
 *
 * <p>实现来源：T030。网关不可用时调用方必须放弃写入，由 Worker 把任务退回队列。
 */
@Component
@ConditionalOnProperty(prefix = "ai.gateway", name = "provider", havingValue = "stub", matchIfMissing = true)
public class HttpAiGatewayAdapter implements AiGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpAiGatewayAdapter.class);
    private static final int CONNECT_TIMEOUT_MS = 2000;
    private static final int READ_TIMEOUT_MS = 10000;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String endpoint;

    public HttpAiGatewayAdapter(@Value("${ai.gateway.url:}") String endpoint, ObjectMapper objectMapper) {
        this.endpoint = endpoint;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT_MS);
        factory.setReadTimeout(READ_TIMEOUT_MS);
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public ExtractionResponse extract(ExtractionRequest request) {
        if (endpoint == null || endpoint.trim().isEmpty()) {
            throw new GatewayUnavailableException("未配置 ai.gateway.url，抽取能力不可用");
        }
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("jobId", Long.valueOf(request.getJobId()));
        body.put("text", request.getJobText());
        body.put("modelVersion", request.getModelVersion());

        try {
            JsonNode node = callOnce(body, request.getTraceId());
            return parse(node);
        } catch (HttpServerErrorException | ResourceAccessException first) {
            log.warn("AI 网关首次调用失败，traceId={}，准备重试一次：{}", request.getTraceId(), first.getMessage());
            try {
                JsonNode node = callOnce(body, request.getTraceId());
                return parse(node);
            } catch (HttpServerErrorException | ResourceAccessException second) {
                throw new GatewayUnavailableException("AI 网关不可用：traceId=" + request.getTraceId(), second);
            }
        }
    }

    private JsonNode callOnce(Map<String, Object> body, String traceId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (traceId != null && !traceId.isEmpty()) {
            headers.set(TraceId.HEADER, traceId);
        }
        ResponseEntity<String> response = restTemplate.exchange(endpoint, HttpMethod.POST,
                new HttpEntity<Map<String, Object>>(body, headers), String.class);
        try {
            return objectMapper.readTree(response.getBody());
        } catch (Exception ex) {
            throw new GatewayUnavailableException("AI 网关返回不可解析：" + ex.getMessage(), ex);
        }
    }

    private ExtractionResponse parse(JsonNode node) {
        List<ExtractedCandidate> candidates = new ArrayList<ExtractedCandidate>();
        JsonNode list = node.path("candidates");
        if (list.isArray()) {
            for (JsonNode item : list) {
                candidates.add(new ExtractedCandidate(item.path("text").asText(),
                        item.path("candidateType").asText("TECH"), item.path("confidence").asDouble(0.0)));
            }
        }
        return new ExtractionResponse(candidates, node.path("modelVersion").asText("unknown"));
    }
}
