package cn.njuit.gateway.filter;

import cn.njuit.common.web.TraceId;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Implements: [T003] 网关验签、TraceId 透传与限流。
 */
class GatewayFilterTest {

    private static final String SECRET = "gateway-test-secret-must-be-32-bytes";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    @Test
    void traceIdGeneratedAndRelayed() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/records").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> seen = new AtomicReference<ServerWebExchange>();
        GatewayFilterChain chain = ex -> {
            seen.set(ex);
            return Mono.empty();
        };

        new TraceIdRelayFilter().filter(exchange, chain).block();

        String header = exchange.getResponse().getHeaders().getFirst(TraceId.HEADER);
        assertThat(header).isNotBlank().hasSize(32);
        assertThat(seen.get()).isNotNull();
    }

    @Test
    void missingTokenReturns401UnifiedBody() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/records").build());

        new JwtAuthFilter(SECRET).filter(exchange, ex -> Mono.empty()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"code\":2001").contains("\"traceId\"");
    }

    @Test
    void validTokenPassesIdentityAndStripsForgery() {
        String token = Jwts.builder().setSubject("u-1001").claim("roles", "ADMIN,TEACHER")
                .signWith(KEY).compact();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/records")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Id", "forged")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> seen = new AtomicReference<ServerWebExchange>();

        new JwtAuthFilter(SECRET).filter(exchange, ex -> {
            seen.set(ex);
            return Mono.empty();
        }).block();

        assertThat(seen.get()).isNotNull();
        assertThat(seen.get().getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("u-1001");
        assertThat(seen.get().getRequest().getHeaders().getFirst("X-User-Roles")).isEqualTo("ADMIN,TEACHER");
    }

    @Test
    void whitelistLoginWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login").build());
        AtomicReference<Boolean> passed = new AtomicReference<Boolean>(false);

        new JwtAuthFilter(SECRET).filter(exchange, ex -> {
            passed.set(true);
            return Mono.empty();
        }).block();

        assertThat(passed.get()).isTrue();
    }

    @Test
    void rateLimitRejectsSecondCall() {
        RateLimitFilter filter = new RateLimitFilter(1);
        MockServerWebExchange first = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/records").build());
        MockServerWebExchange second = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/records").build());

        filter.filter(first, ex -> Mono.empty()).block();
        filter.filter(second, ex -> Mono.empty()).block();

        assertThat(second.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
