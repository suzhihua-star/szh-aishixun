package cn.njuit.data.application.ingest;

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
 * 通过 HTTP 在 system-service 登记复核单（review_request）。
 *
 * <p>复核单由系统服务持有，data-service 只发起；失败时不让导入失败，
 * 返回 false 由控制层提示「复核单创建失败，可稍后重试」。</p>
 */
@Component
public class HttpReviewGateway implements ReviewGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpReviewGateway.class);

    private final RestTemplate restTemplate;
    private final String systemUri;

    public HttpReviewGateway(@Value("${app.review.system-uri:http://127.0.0.1:8081}") String systemUri) {
        this.systemUri = systemUri;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public boolean requestReview(long batchId, long requestedBy, int rowCount) {
        try {
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("reviewType", "OVERWRITE_IMPORT");
            body.put("objectType", "IMPORT_BATCH");
            body.put("objectId", Long.valueOf(batchId));
            body.put("reason", "覆盖导入待复核：" + rowCount + " 行（INV-10）");
            body.put("requestedBy", Long.valueOf(requestedBy));
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-User-Id", String.valueOf(requestedBy));
            restTemplate.postForEntity(systemUri + "/api/v1/reviews",
                    new HttpEntity<Map<String, Object>>(body, headers), String.class);
            return true;
        } catch (Exception e) {
            log.warn("复核单创建失败 batchId={}：{}", Long.valueOf(batchId), e.getMessage());
            return false;
        }
    }
}
