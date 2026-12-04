package cn.njuit.common.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * TraceId 入口过滤器：读取 {@code X-Trace-Id}，缺失时生成，写入 MDC 并回写响应头。
 *
 * <p>实现来源：T002 / plan.md#1 D7。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(TraceIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = TraceId.normalize(request.getHeader(TraceId.HEADER));
        MDC.put(TraceId.MDC_KEY, traceId);
        // 网关已写过响应头时保持原值，避免出现「id,id」重复（T062）
        if (!response.containsHeader(TraceId.HEADER)) {
            response.setHeader(TraceId.HEADER, traceId);
        }
        // 每个请求一行，便于把响应头、应用日志、审计 request_id 三处串起来（T062）。
        LOG.info("request {} {} traceId={}", request.getMethod(), request.getRequestURI(), traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TraceId.MDC_KEY);
        }
    }
}
