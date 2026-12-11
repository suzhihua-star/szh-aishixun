package cn.njuit.ai.ai;

import cn.njuit.ai.application.forecast.AiUnavailableException;
import cn.njuit.ai.application.forecast.MimoForecastClient;
import cn.njuit.common.web.TraceId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MiMo 预测分析 HTTP 实现（OpenAI 兼容 /chat/completions）。
 *
 * <p>模型返回结构化 JSON；服务端只接受“数值 + 区间 + 方法说明”齐全且区间包含点估计的结果，
 * 缺年度、区间倒挂或非有限数一律视为不可用，不写半成品（INV-03 / AC-13）。
 */
@Component
public class HttpMimoForecastClient implements MimoForecastClient {

    private static final Logger log = LoggerFactory.getLogger(HttpMimoForecastClient.class);
    private static final int RETRY_BACKOFF_MS = 500;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final MimoForecastPromptCatalog promptCatalog;
    private final String chatUrl;
    private final String apiKey;
    private final String model;

    public HttpMimoForecastClient(
            @Value("${ai.mimo.base-url:https://api.xiaomimimo.com/v1}") String baseUrl,
            @Value("${ai.mimo.api-key:}") String apiKey,
            @Value("${ai.mimo.model:mimo-v2.6-flash}") String model,
            @Value("${ai.mimo.timeout-ms:30000}") int timeoutMs,
            @Value("${ai.mimo.prompt-file:docs/prompts/ai-business-prompts.md}") String promptFile,
            ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.promptCatalog = new MimoForecastPromptCatalog(promptFile);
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
    public boolean available() {
        return !apiKey.isEmpty();
    }

    @Override
    public Result forecast(Request request) {
        if (!available()) {
            throw new AiUnavailableException("MIMO_API_KEY 未配置，无法使用 MiMo 预测分析");
        }
        Map<String, Object> body = buildBody(request);
        try {
            JsonNode root = callOnce(body, request);
            return parse(root, request);
        } catch (HttpClientErrorException.TooManyRequests | HttpServerErrorException | ResourceAccessException first) {
            log.warn("MiMo 预测首次调用失败（entity={}/{}），500ms 后重试一次：{}",
                    request.getEntityType(), request.getEntityId(), first.getMessage());
            sleepQuietly();
            try {
                JsonNode root = callOnce(body, request);
                return parse(root, request);
            } catch (HttpClientErrorException.TooManyRequests | HttpServerErrorException | ResourceAccessException second) {
                throw new AiUnavailableException("MiMo 预测服务暂不可用，请稍后重试或切换本地模型", second);
            }
        } catch (HttpClientErrorException ex) {
            throw new AiUnavailableException("MiMo 预测请求被拒绝（HTTP " + ex.getRawStatusCode() + "），请检查 Key 与模型配置", ex);
        }
    }

    private Map<String, Object> buildBody(Request request) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", model);
        body.put("temperature", Double.valueOf(0.2));
        body.put("max_completion_tokens", Integer.valueOf(2000));
        body.put("response_format", singletonJsonObject());

        ArrayNode messages = objectMapper.createArrayNode();
        ObjectNode system = objectMapper.createObjectNode();
        system.put("role", "system");
        system.put("content", promptCatalog.prompt());
        messages.add(system);

        ObjectNode user = objectMapper.createObjectNode();
        user.put("role", "user");
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("entity_type", request.getEntityType());
        payload.put("entity_id", request.getEntityId());
        payload.put("region_code", request.getRegionCode());
        payload.put("horizon_years", request.getHorizonYears());
        payload.put("last_year", lastYear(request.getHistory()));

        ArrayNode series = payload.putArray("series");
        for (Map<String, Object> row : request.getHistory()) {
            ObjectNode item = series.addObject();
            item.put("period", String.valueOf(row.get("period")));
            item.put("value", ((Number) row.get("metricValue")).doubleValue());
        }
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

    private JsonNode callOnce(Map<String, Object> body, Request request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("api-key", apiKey);
        String traceId = TraceId.current();
        if (traceId != null && !traceId.isEmpty()) {
            headers.set(TraceId.HEADER, traceId);
        }
        ResponseEntity<String> response = restTemplate.exchange(chatUrl, HttpMethod.POST,
                new HttpEntity<Map<String, Object>>(body, headers), String.class);
        String text = response.getBody();
        if (text == null || text.trim().isEmpty()) {
            throw new AiUnavailableException("MiMo 预测返回空响应");
        }
        try {
            return objectMapper.readTree(text);
        } catch (Exception ex) {
            throw new AiUnavailableException("MiMo 预测响应不是合法 JSON", ex);
        }
    }

    private Result parse(JsonNode root, Request request) {
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.size() == 0) {
            throw new AiUnavailableException("MiMo 预测响应缺少 choices");
        }
        String content = choices.get(0).path("message").path("content").asText("");
        if (content.trim().isEmpty()) {
            throw new AiUnavailableException("MiMo 预测返回空内容");
        }
        JsonNode result;
        try {
            result = objectMapper.readTree(content);
        } catch (Exception ex) {
            throw new AiUnavailableException("MiMo 预测输出不是 JSON：" + abbreviate(content), ex);
        }

        int lastYear = lastYear(request.getHistory());
        List<Point> points = new ArrayList<Point>();
        JsonNode forecast = result.path("forecast");
        if (!forecast.isArray()) {
            log.warn("MiMo 预测输出缺少 forecast 数组，原始内容：{}", abbreviate(content));
            throw new AiUnavailableException("MiMo 预测输出缺少 forecast 数组");
        }
        for (JsonNode item : forecast) {
            int year = item.path("year").asInt(0);
            double value = item.path("value").asDouble(Double.NaN);
            double lower = item.path("lower").asDouble(Double.NaN);
            double upper = item.path("upper").asDouble(Double.NaN);
            if (year < lastYear + 1 || year > lastYear + request.getHorizonYears()) {
                continue;
            }
            validatePoint(year, value, lower, upper);
            points.add(new Point(year, value, lower, upper));
        }
        for (int k = 1; k <= request.getHorizonYears(); k++) {
            final int expected = lastYear + k;
            boolean found = false;
            for (Point point : points) {
                if (point.getYear() == expected) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new AiUnavailableException("MiMo 预测缺少 " + expected + " 年结果，请重试");
            }
        }

        String analysis = result.path("analysis").asText("").trim();
        String methodNote = result.path("method_note").asText("").trim();
        if (methodNote.isEmpty()) {
            methodNote = "MiMo 大模型分析（" + model + "）";
        }
        String modelVersion = root.path("model").asText(model);
        return new Result(points, analysis, methodNote, modelVersion);
    }

    private void validatePoint(int year, double value, double lower, double upper) {
        if (Double.isNaN(value) || Double.isInfinite(value)
                || Double.isNaN(lower) || Double.isInfinite(lower)
                || Double.isNaN(upper) || Double.isInfinite(upper)) {
            throw new AiUnavailableException("MiMo 预测返回非有限数值：" + year);
        }
        if (value < 0 || lower < 0) {
            throw new AiUnavailableException("MiMo 预测返回负需求值：" + year);
        }
        if (lower > value || value > upper) {
            throw new AiUnavailableException("MiMo 预测区间未包含点估计：" + year);
        }
    }

    private int lastYear(List<Map<String, Object>> history) {
        if (history.isEmpty()) {
            throw new IllegalArgumentException("预测历史为空，无法调用 MiMo");
        }
        String period = String.valueOf(history.get(history.size() - 1).get("period"));
        return Integer.parseInt(period.substring(0, 4));
    }

    private String abbreviate(String text) {
        String oneLine = text.replaceAll("\\s+", " ");
        return oneLine.length() <= 160 ? oneLine : oneLine.substring(0, 160) + "...";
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
