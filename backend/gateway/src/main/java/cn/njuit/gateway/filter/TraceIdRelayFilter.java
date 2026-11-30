package cn.njuit.gateway.filter;

import cn.njuit.common.web.TraceId;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * TraceId 中继：统一为每个请求确定 TraceId，回写响应头并透传给下游。
 *
 * <p>实现来源：T003 / plan.md#1 D7。
 */
@Component
public class TraceIdRelayFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String traceId = TraceId.normalize(exchange.getRequest().getHeaders().getFirst(TraceId.HEADER));
        ServerWebExchange mutated = exchange.mutate()
                .request(builder -> builder.headers(headers -> headers.set(TraceId.HEADER, traceId)))
                .build();
        mutated.getResponse().getHeaders().set(TraceId.HEADER, traceId);
        return chain.filter(mutated);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
