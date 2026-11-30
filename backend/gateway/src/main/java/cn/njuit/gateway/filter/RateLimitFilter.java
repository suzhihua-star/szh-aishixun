package cn.njuit.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 单机固定窗口限流：按客户端 IP 每分钟 {@code gateway.rate-limit.per-minute} 次。
 *
 * <p>实现来源：T003（限流）。首版单实例，不引入 Redis 令牌桶。
 * <p>注意：契约缺失 429 语义，暂用业务码 2005，待在 docs/api-contract.md 补齐。
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private static final long WINDOW_MILLIS = 60_000L;

    private final int perMinute;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, Window> windows = new ConcurrentHashMap<String, Window>();

    public RateLimitFilter(@Value("${gateway.rate-limit.per-minute:600}") int perMinute) {
        this.perMinute = perMinute;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String client = clientKey(exchange);
        long now = System.currentTimeMillis();
        Window window = windows.compute(client, (key, existing) -> {
            if (existing == null || now - existing.start >= WINDOW_MILLIS) {
                return new Window(now, 1);
            }
            existing.count++;
            return existing;
        });
        if (window.count > perMinute) {
            return tooManyRequests(exchange);
        }
        return chain.filter(exchange);
    }

    private String clientKey(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        return remote == null || remote.getAddress() == null
                ? "unknown" : remote.getAddress().getHostAddress();
    }

    private Mono<Void> tooManyRequests(ServerWebExchange exchange) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("code", 2005);
        body.put("message", "请求过于频繁，请稍后再试");
        body.put("data", null);
        body.put("traceId", text(exchange));
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (Exception ex) {
            bytes = "{\"code\":2005,\"message\":\"请求过于频繁\",\"data\":null,\"traceId\":\"\"}"
                    .getBytes(StandardCharsets.UTF_8);
        }
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private String text(ServerWebExchange exchange) {
        String traceId = exchange.getResponse().getHeaders().getFirst("X-Trace-Id");
        return traceId == null ? "" : traceId;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 5;
    }

    private static final class Window {
        private final long start;
        private int count;

        private Window(long start, int count) {
            this.start = start;
            this.count = count;
        }
    }
}
