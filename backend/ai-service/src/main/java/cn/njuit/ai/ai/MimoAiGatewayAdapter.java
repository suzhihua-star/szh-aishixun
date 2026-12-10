package cn.njuit.ai.ai;

import cn.njuit.ai.domain.ai.AiGateway;
import cn.njuit.common.web.TraceId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 小米 MiMo 开放平台的 AiGateway 适配器（OpenAI 兼容协议）。
 *
 * <p>协议要点（2026-12 官方文档）：Base URL {@code https://api.xiaomimimo.com/v1}，
 * {@code POST /chat/completions}，鉴权支持 {@code api-key} 头或 Bearer；支持
 * {@code response_format: json_object} 的结构化输出。实现来源：T080 / ARCH-D5。</p>
 *
 * <p>失败语义与 stub 适配器一致：429/5xx/超时重试一次后仍失败，统一抛
 * {@link GatewayUnavailableException}，由 Worker 把任务退回队列，不写半成品结果。</p>
 */
@Component
@ConditionalOnProperty(prefix = "ai.gateway", name = "provider", havingValue = "mimo")
public class MimoAiGatewayAdapter implements AiGateway {

    private static final Logger log = LoggerFactory.getLogger(MimoAiGatewayAdapter.class);
    private static final int RETRY_BACKOFF_MS = 500;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final MimoPromptCatalog promptCatalog;
    private final String chatUrl;
    private final String apiKey;
    private final String model;

    @org.springframework.beans.factory.annotation.Autowired
    public MimoAiGatewayAdapter(
            @Value("${ai.mimo.base-url:https://api.xiaomimimo.com/v1}") String baseUrl,
            @Value("${ai.mimo.api-key:}") String apiKey,
            @Value("${ai.mimo.model:mimo-v2.6-flash}") String model,
            @Value("${ai.mimo.timeout-ms:30000}") int timeoutMs,
            @Value("${ai.mimo.prompt-file:docs/prompts/ai-business-prompts.md}") String promptFile,
            ObjectMapper objectMapper) {
        this(objectMapper, new MimoPromptCatalog(promptFile), baseUrl, apiKey, model, timeoutMs);
    }

    /** 测试可直接注入目录与参数，避免读环境。 */
    MimoAiGatewayAdapter(ObjectMapper objectMapper, MimoPromptCatalog promptCatalog,
                         String baseUrl, String apiKey, String model, int timeoutMs) {
        this.objectMapper = objectMapper;
        this.promptCatalog = promptCatalog;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        String base = baseUrl == null || baseUrl.trim().isEmpty()
                ? "https://api.xiaomimimo.com/v1" : trimTrailingSlash(baseUrl.trim());
        this.chatUrl = base + "/chat/completions";
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.min(5000, timeoutMs));
        factory.setReadTimeout(timeoutMs);
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public ExtractionResponse extract(ExtractionRequest request) {
        if (apiKey.isEmpty()) {
            throw new GatewayUnavailableException("MIMO_API_KEY 未配置，AI 抽取不可用");
        }
        Map<String, Object> body = buildBody(request);
        try {
            JsonNode node = callOnce(body, request.getTraceId());
            return parse(node, request);
        } catch (HttpClientErrorException.TooManyRequests | HttpServerErrorException | ResourceAccessException first) {
            log.warn("MiMo 首次调用失败（traceId={}），500ms 后重试一次：{}",
                    request.getTraceId(), first.getMessage());
            sleepQuietly();
            try {
                JsonNode node = callOnce(body, request.getTraceId());
                return parse(node, request);
            } catch (HttpClientErrorException.TooManyRequests | HttpServerErrorException | ResourceAccessException second) {
                throw new GatewayUnavailableException("MiMo 不可用：traceId=" + request.getTraceId(), second);
            }
        }
    }

    private Map<String, Object> buildBody(ExtractionRequest request) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", model);
        body.put("temperature", Double.valueOf(0.2));
        body.put("max_completion_tokens", Integer.valueOf(1200));
        body.put("response_format", singletonJsonObject());

        ArrayNode messages = objectMapper.createArrayNode();
        ObjectNode system = objectMapper.createObjectNode();
        system.put("role", "system");
        system.put("content", promptCatalog.prompt());
        messages.add(system);

        ObjectNode user = objectMapper.createObjectNode();
        user.put("role", "user");
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("job_id", request.getJobId());
        payload.put("text", request.getJobText());
        user.put("content", payload.toString());
        messages.add(user);
        body.put("messages", messages);
        return body;
    }

    private Map<String, Object> singletonJsonObject() {
        Map<String, Object> format = new LinkedHashMap<String, Object>();
        format.put("type", "json_object");
        return format;
    }

    private JsonNode callOnce(Map<String, Object> body, String traceId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("api-key", apiKey);
        if (traceId != null && !traceId.isEmpty()) {
            headers.set(TraceId.HEADER, traceId);
        }
        ResponseEntity<String> response = restTemplate.exchange(chatUrl, HttpMethod.POST,
                new HttpEntity<Map<String, Object>>(body, headers), String.class);
        String text = response.getBody();
        if (text == null || text.trim().isEmpty()) {
            throw new GatewayUnavailableException("MiMo 返回空响应");
        }
        try {
            return objectMapper.readTree(text);
        } catch (Exception ex) {
            throw new GatewayUnavailableException("MiMo 响应不是合法 JSON", ex);
        }
    }

    private ExtractionResponse parse(JsonNode root, ExtractionRequest request) {
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.size() == 0) {
            throw new GatewayUnavailableException("MiMo 响应缺少 choices");
        }
        String content = choices.get(0).path("message").path("content").asText("");
        if (content.trim().isEmpty()) {
            throw new GatewayUnavailableException("MiMo 返回空内容");
        }
        JsonNode result;
        try {
            result = objectMapper.readTree(content);
        } catch (Exception ex) {
            throw new GatewayUnavailableException("MiMo 输出不是 JSON：" + abbreviate(content), ex);
        }
        List<ExtractedCandidate> candidates = new ArrayList<ExtractedCandidate>();
        JsonNode array = result.path("candidates");
        if (array.isArray()) {
            for (JsonNode item : array) {
                String name = item.path("name").asText("").trim();
                String evidence = item.path("evidence").asText("").trim();
                if (name.isEmpty()) {
                    continue;
                }
                // evidence 必须是原文子串，模型偶发改写时直接丢弃该候选（AC-09 的防幻觉要求）
                if (!evidence.isEmpty() && !request.getJobText().contains(evidence)) {
                    continue;
                }
                double confidence = item.path("confidence").asDouble(0d);
                confidence = Math.max(0d, Math.min(1d, confidence));
                String category = normalizeCategory(item.path("category").asText(""));
                candidates.add(new ExtractedCandidate(name, category, confidence));
            }
        }
        String modelVersion = root.path("model").asText(model);
        return new ExtractionResponse(candidates, modelVersion);
    }

    private String abbreviate(String text) {
        String oneLine = text.replaceAll("\\s+", " ");
        return oneLine.length() <= 120 ? oneLine : oneLine.substring(0, 120) + "...";
    }

    /**
     * 提示词契约用 SKILL，库表 FIELD-154 只接受 TECH/TOOL/ENGINEERING/DOMAIN/GENERAL。
     * 这里做一次显式映射，未知值落 GENERAL，避免 ENUM 截断导致整批抽取 500。
     */
    static String normalizeCategory(String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase();
        if ("SKILL".equals(value) || "TECH".equals(value) || "LANGUAGE".equals(value) || "FRAMEWORK".equals(value)) {
            return "TECH";
        }
        if ("TOOL".equals(value) || "ENGINEERING".equals(value) || "DOMAIN".equals(value)) {
            return value;
        }
        return "GENERAL";
    }

    private void sleepQuietly() {
        try {
            Thread.sleep(RETRY_BACKOFF_MS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
