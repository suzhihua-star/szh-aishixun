package cn.njuit.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 路由表：前缀与服务归属对齐 plan.md#2 与 docs/api-contract.md#1。
 *
 * <p>实现来源：T003。
 */
@Configuration
public class RouteConfig {

    @Bean
    public RouteLocator industryRoutes(RouteLocatorBuilder builder,
                                       @Value("${services.system-uri}") String systemUri,
                                       @Value("${services.data-uri}") String dataUri,
                                       @Value("${services.ai-uri}") String aiUri,
                                       @Value("${services.curriculum-uri}") String curriculumUri) {
        return builder.routes()
                .route("system-service", r -> r
                        .path("/api/v1/auth/**", "/api/v1/users/**", "/api/v1/roles/**", "/api/v1/audit/**", "/api/v1/reviews/**")
                        .uri(systemUri))
                .route("data-service", r -> r
                        .path("/api/v1/sources/**", "/api/v1/batches/**", "/api/v1/imports/**",
                                "/api/v1/enterprises/**", "/api/v1/jobs/**", "/api/v1/postings/**",
                                "/api/v1/skills/**", "/api/v1/records/**", "/api/v1/stats/**",
                                "/api/v1/proposals/**", "/api/v1/regions/**", "/api/v1/datasets/**")
                        .uri(dataUri))
                .route("ai-service", r -> r
                        .path("/api/v1/extract/**", "/api/v1/forecasts/**", "/api/v1/alerts/**",
                                "/api/v1/models/**")
                        .uri(aiUri))
                .route("curriculum-service", r -> r
                        .path("/api/v1/courses/**", "/api/v1/cases/**", "/api/v1/knowledge-points/**",
                            "/api/v1/mappings/**")
                        .uri(curriculumUri))
                .build();
    }
}
