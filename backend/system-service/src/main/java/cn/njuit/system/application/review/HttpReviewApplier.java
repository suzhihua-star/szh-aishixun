package cn.njuit.system.application.review;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 复核通过后回调 data-service，让覆盖写入真正生效（INV-10）。
 *
 * <p>失败时抛出运行时异常，由调用方回滚裁决，避免「审过了但没生效」。</p>
 */
@Component
public class HttpReviewApplier implements ReviewApplier {

    private static final Logger log = LoggerFactory.getLogger(HttpReviewApplier.class);

    private final RestTemplate restTemplate;
    private final String dataUri;

    public HttpReviewApplier(@Value("${app.review.data-uri:http://127.0.0.1:8082}") String dataUri) {
        this.dataUri = dataUri;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(10000);
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public void apply(long batchId, long reviewerId, long reviewId) {
        try {
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("approved", Boolean.TRUE);
            body.put("reviewerId", Long.valueOf(reviewerId));
            body.put("reviewId", Long.valueOf(reviewId));
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-User-Id", String.valueOf(reviewerId));
            restTemplate.postForEntity(dataUri + "/api/v1/imports/" + batchId + "/review",
                    new HttpEntity<Map<String, Object>>(body, headers), String.class);
            log.info("覆盖导入已生效 batchId={} reviewId={}", Long.valueOf(batchId), Long.valueOf(reviewId));
        } catch (Exception e) {
            throw new IllegalStateException("覆盖生效失败，复核已回滚：" + e.getMessage(), e);
        }
    }
}
