package cn.njuit.gateway.filter;

import cn.njuit.common.web.ErrorCode;
import cn.njuit.common.web.TraceId;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一验签与身份透传：无效令牌直接 401，客户端伪造的身份头一律剥离。
 *
 * <p>实现来源：T003 / plan.md#1 D5、spec.md INV-02。
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String USER_ROLES_HEADER = "X-User-Roles";
    private static final String USER_NAME_HEADER = "X-User-Name";

    private static final List<String> WHITELIST = Arrays.asList(
            "/actuator/**", "/api/v1/auth/login");

    private final AntPathMatcher matcher = new AntPathMatcher();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SecretKey key;

    public JwtAuthFilter(@Value("${jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("jwt.secret 至少 32 字节，当前 " + bytes.length);
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequest().getMethodValue()) || isWhitelisted(path)) {
            return chain.filter(exchange);
        }

        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return unauthorized(exchange);
        }

        Claims claims;
        try {
            claims = Jwts.parserBuilder().setSigningKey(key).build()
                    .parseClaimsJws(authorization.substring(BEARER_PREFIX.length()))
                    .getBody();
        } catch (JwtException | IllegalArgumentException ex) {
            return unauthorized(exchange);
        }

        String userId = claims.getSubject();
        if (userId == null || userId.trim().isEmpty()) {
            return unauthorized(exchange);
        }
        String roles = rolesAsCsv(claims.get("roles"));
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                    headers.remove(USER_NAME_HEADER);
                    headers.set(USER_ID_HEADER, userId);
                    Object name = claims.get("username");
                    if (name != null) {
                        headers.set(USER_NAME_HEADER, String.valueOf(name));
                    }
                    if (roles != null && !roles.trim().isEmpty()) {
                        headers.set(USER_ROLES_HEADER, roles);
                    }
                })
                .build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    /** JWT 里的 roles 是数组，统一转成逗号分隔字符串透传；单值/空值也兼容。 */
    private String rolesAsCsv(Object claim) {
        if (claim == null) {
            return null;
        }
        if (claim instanceof List) {
            StringBuilder builder = new StringBuilder();
            for (Object item : (List<?>) claim) {
                if (item == null) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append(',');
                }
                builder.append(item.toString());
            }
            return builder.toString();
        }
        return claim.toString();
    }

    private boolean isWhitelisted(String path) {
        for (String pattern : WHITELIST) {
            if (matcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        String traceId = exchange.getResponse().getHeaders().getFirst(TraceId.HEADER);
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("code", ErrorCode.UNAUTHENTICATED.code());
        body.put("message", ErrorCode.UNAUTHENTICATED.defaultMessage());
        body.put("data", null);
        body.put("traceId", traceId == null ? "" : traceId);

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (Exception ex) {
            bytes = "{\"code\":2001,\"message\":\"未登录或令牌失效\",\"data\":null,\"traceId\":\"\"}"
                    .getBytes(StandardCharsets.UTF_8);
        }
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
