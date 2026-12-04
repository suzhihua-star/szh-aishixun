package cn.njuit.gateway.filter;

import cn.njuit.common.web.TraceId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * TraceId 中继：统一为每个请求确定 TraceId，回写响应头并透传给下游。
 *
 * <p>实现来源：T003 / T062 / plan.md#1 D7。响应头在 beforeCommit 时 set（覆盖下游回写的同名头），
 * 避免出现「id,id」重复；网关日志显式打印 traceId，便于与响应头、下游日志、审计 request_id 对照。</p>
 */
@Component
public class TraceIdRelayFilter implements GlobalFilter, Ordered {

    private static final Logger LOG = LoggerFactory.getLogger(TraceIdRelayFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String traceId = TraceId.normalize(exchange.getRequest().getHeaders().getFirst(TraceId.HEADER));
        ServerWebExchange mutated = exchange.mutate()
                .request(builder -> builder.headers(headers -> headers.set(TraceId.HEADER, traceId)))
                .build();
        // 立即写一次，便于测试与调用方在响应提交前读取；提交前再确保一次（set 幂等，不会出现重复值）
        mutated.getResponse().getHeaders().set(TraceId.HEADER, traceId);
        mutated.getResponse().beforeCommit(() -> {
            mutated.getResponse().getHeaders().set(TraceId.HEADER, traceId);
            return Mono.empty();
        });
        LOG.info("gateway {} {} traceId={}", exchange.getRequest().getMethod(),
                exchange.getRequest().getURI().getPath(), traceId);
        return chain.filter(mutated);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
