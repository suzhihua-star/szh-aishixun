package cn.njuit.data.application.proposal;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * 查询 ai-service 的已发布预测结果。
 *
 * <p>年度建议需要一条 PUBLISHED 预测作为依据，但 forecast_result 属于 ai_db，
 * data-service 不能跨 schema 直接读表（db-design §4.1），因此通过 ai-service 的
 * 只读接口取 ID，证据链只保存逻辑引用。
 */
@Component
public class ForecastLookupClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public ForecastLookupClient(
            @Value("${ai-service.base-url:http://127.0.0.1:8083}") String baseUrl) {
        this.restTemplate = new RestTemplate();
        this.baseUrl = trimTrailingSlash(baseUrl);
    }

    /**
     * 返回最新一条已发布预测结果 ID；没有已发布结果时返回 null。
     *
     * @throws IllegalStateException ai-service 不可达或返回异常时抛出，调用方转成可读的 409
     */
    public Long latestPublishedId() {
        try {
            Map<?, ?> body = restTemplate.getForObject(
                    baseUrl + "/api/v1/forecasts/latest-published", Map.class);
            Object data = body == null ? null : body.get("data");
            if (data == null) {
                return null;
            }
            if (data instanceof Number) {
                return ((Number) data).longValue();
            }
            return Long.valueOf(String.valueOf(data));
        } catch (RestClientException ex) {
            throw new IllegalStateException("预测服务不可用，暂不能生成年度建议", ex);
        }
    }

    private static String trimTrailingSlash(String url) {
        if (url == null || url.isEmpty()) {
            return "http://127.0.0.1:8083";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
