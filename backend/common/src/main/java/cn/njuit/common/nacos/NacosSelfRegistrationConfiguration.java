package cn.njuit.common.nacos;

import com.alibaba.cloud.nacos.NacosDiscoveryProperties;
import com.alibaba.nacos.api.NacosFactory;
import com.alibaba.nacos.api.PropertyKeyConst;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * 自注册兜底：nacos-client 2.2.0 在容器映射端口上首次 gRPC 握手可能慢于
 * Spring Cloud 的注册时机，直接注册会抛 "Client not connected, current status: STARTING"，
 * 导致服务启动失败。这里让服务先正常启动，再后台重试注册，避免把中间件抖动放大成启动失败。
 *
 * <p>启用方式：application.yml 里设置 {@code app.nacos.self-register: true}，
 * 同时把 SCA 自动注册关掉（{@code spring.cloud.nacos.discovery.register-enabled: false}）。
 */
@Configuration
@ConditionalOnClass(name = "com.alibaba.cloud.nacos.NacosDiscoveryProperties")
@ConditionalOnProperty(name = "nacos-self-register", havingValue = "true")
public class NacosSelfRegistrationConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(NacosSelfRegistrationConfiguration.class);
    private static final int MAX_ATTEMPTS = 30;
    private static final long RETRY_INTERVAL_MS = 2000L;

    @Bean
    public ApplicationRunner nacosSelfRegisterRunner(NacosDiscoveryProperties properties,
                                                     org.springframework.core.env.Environment environment) {
        return args -> {
            int port = resolvePort(properties, environment);
            Thread thread = new Thread(() -> registerWithRetry(properties, port), "nacos-self-register");
            thread.setDaemon(true);
            thread.start();
        };
    }

    /**
     * SCA 在正常注册路径里会把 server.port 写入 NacosDiscoveryProperties；
     * 我们绕过自动注册后该字段可能仍是 -1，因此显式从 Environment 兜底。
     */
    private int resolvePort(NacosDiscoveryProperties properties,
                            org.springframework.core.env.Environment environment) {
        if (properties.getPort() > 0) {
            return properties.getPort();
        }
        String configured = environment.getProperty("server.port");
        if (configured != null && !configured.trim().isEmpty()) {
            return Integer.parseInt(configured.trim());
        }
        return 8080;
    }

    private void registerWithRetry(NacosDiscoveryProperties properties, int port) {
        Properties clientProperties = new Properties();
        clientProperties.put(PropertyKeyConst.SERVER_ADDR, properties.getServerAddr());
        if (hasText(properties.getNamespace())) {
            clientProperties.put(PropertyKeyConst.NAMESPACE, properties.getNamespace());
        }
        if (hasText(properties.getUsername())) {
            clientProperties.put(PropertyKeyConst.USERNAME, properties.getUsername());
            clientProperties.put(PropertyKeyConst.PASSWORD, properties.getPassword());
        }
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                NamingService namingService = NacosFactory.createNamingService(clientProperties);
                Instance instance = instanceOf(properties, port);
                namingService.registerInstance(properties.getService(), properties.getGroup(), instance);
                LOG.info("nacos self-register ok: service={}, group={}, instance={}:{}",
                        properties.getService(), properties.getGroup(), instance.getIp(), instance.getPort());
                return;
            } catch (Exception ex) {
                LOG.warn("nacos self-register attempt {}/{} failed: {}", attempt, MAX_ATTEMPTS, ex.getMessage());
                sleep();
            }
        }
        LOG.error("nacos self-register gave up after {} attempts; service keeps running without registration",
                MAX_ATTEMPTS);
    }

    private Instance instanceOf(NacosDiscoveryProperties properties, int port) throws Exception {
        Instance instance = new Instance();
        instance.setIp(hasText(properties.getIp())
                ? properties.getIp() : InetAddress.getLocalHost().getHostAddress());
        instance.setPort(port);
        instance.setWeight(properties.getWeight());
        instance.setEphemeral(properties.isEphemeral());
        if (hasText(properties.getClusterName())) {
            instance.setClusterName(properties.getClusterName());
        }
        Map<String, String> metadata = new HashMap<>();
        if (properties.getMetadata() != null) {
            metadata.putAll(properties.getMetadata());
        }
        metadata.put("preserved.register.source", "SPRING_CLOUD");
        instance.setMetadata(metadata);
        return instance;
    }

    private void sleep() {
        try {
            Thread.sleep(RETRY_INTERVAL_MS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
