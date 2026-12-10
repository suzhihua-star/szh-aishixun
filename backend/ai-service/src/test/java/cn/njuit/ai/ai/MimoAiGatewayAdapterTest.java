package cn.njuit.ai.ai;

import cn.njuit.ai.domain.ai.AiGateway;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MiMo 适配器：成功解析、429 重试、非 JSON 输出、缺少 Key 四条主路径。
 * 网络行为用本地 HttpServer 模拟，不访问真实 MiMo。实现来源：T080 / AC-09。
 */
class MimoAiGatewayAdapterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void parsesCandidatesAndDropsFabricatedEvidence() {
        AtomicInteger hits = new AtomicInteger();
        respondWith(200, chatResponse(
                "{\"candidates\":["
                        + "{\"name\":\"Spring Boot\",\"category\":\"TOOL\",\"evidence\":\"Spring Boot\",\"confidence\":0.92},"
                        + "{\"name\":\"Kafka\",\"category\":\"TOOL\",\"evidence\":\"Kafka\",\"confidence\":0.9}"
                        + "],\"unparsable\":false,\"notes\":\"\"}"), hits);
        MimoAiGatewayAdapter adapter = adapter("sk-test");

        AiGateway.ExtractionResponse response = adapter.extract(request("负责 Java 与 Spring Boot 开发"));
        List<AiGateway.ExtractedCandidate> candidates = response.getCandidates();

        assertEquals(1, candidates.size(), "evidence 不在原文里的候选必须丢弃");
        assertEquals("Spring Boot", candidates.get(0).getText());
        assertEquals("TOOL", candidates.get(0).getCandidateType());
        assertEquals(0.92d, candidates.get(0).getConfidence(), 0.0001d);
        assertEquals("mimo-v2.6-flash", response.getModelVersion());
        assertEquals(1, hits.get());
    }

    @Test
    void retriesOnceOn429ThenSucceeds() {
        AtomicInteger hits = new AtomicInteger();
        server.createContext("/v1/chat/completions", exchange -> {
            int call = hits.incrementAndGet();
            if (call == 1) {
                respond(exchange, 429, "{\"error\":{\"message\":\"rate limited\"}}");
            } else {
                respond(exchange, 200, chatResponse(
                        "{\"candidates\":[{\"name\":\"Spring Boot\",\"category\":\"TOOL\",\"evidence\":\"Spring Boot\",\"confidence\":0.8}]}"));
            }
        });
        server.start();

        AiGateway.ExtractionResponse response = adapter("sk-test").extract(request("Spring Boot 开发"));

        assertEquals(1, response.getCandidates().size());
        assertEquals(2, hits.get(), "429 后应重试一次");
    }

    @Test
    void invalidJsonContentIsGatewayUnavailable() {
        respondWith(200, chatResponse("这不是 JSON"), new AtomicInteger());
        MimoAiGatewayAdapter adapter = adapter("sk-test");

        AiGateway.GatewayUnavailableException ex = assertThrows(AiGateway.GatewayUnavailableException.class,
                () -> adapter.extract(request("Java 开发")));
        assertTrue(ex.getMessage().contains("JSON"));
    }

    @Test
    void blankKeyFailsFastWithoutRequest() {
        AtomicInteger hits = new AtomicInteger();
        respondWith(200, chatResponse("{}"), hits);
        MimoAiGatewayAdapter adapter = adapter("  ");

        assertThrows(AiGateway.GatewayUnavailableException.class,
                () -> adapter.extract(request("Java 开发")));
        assertEquals(0, hits.get(), "没有 Key 时不应发起请求");
    }

    @Test
    void categorizesSkillAndUnknownForDbEnum() {
        // 提示词契约写 SKILL，库表 ENUM 只收 TECH/TOOL/ENGINEERING/DOMAIN/GENERAL。
        assertEquals("TECH", MimoAiGatewayAdapter.normalizeCategory("SKILL"));
        assertEquals("TECH", MimoAiGatewayAdapter.normalizeCategory(" tech "));
        assertEquals("ENGINEERING", MimoAiGatewayAdapter.normalizeCategory("engineering"));
        assertEquals("GENERAL", MimoAiGatewayAdapter.normalizeCategory("框架类"));
        assertEquals("GENERAL", MimoAiGatewayAdapter.normalizeCategory(null));
    }

    private MimoAiGatewayAdapter adapter(String key) {
        return new MimoAiGatewayAdapter(objectMapper, new MimoPromptCatalog(null),
                baseUrl, key, "mimo-v2.6-flash", 3000);
    }

    private AiGateway.ExtractionRequest request(String text) {
        return new AiGateway.ExtractionRequest(7L, text, "mimo-v2.6-flash", "trace-test-1");
    }

    private void respondWith(int status, String body, AtomicInteger hits) {
        server.createContext("/v1/chat/completions", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                hits.incrementAndGet();
                // 校验鉴权头与结构化输出参数确实发出
                assertEquals("sk-test", exchange.getRequestHeaders().getFirst("api-key"));
                String requestBody = readBody(exchange.getRequestBody());
                assertTrue(requestBody.contains("\"response_format\""), "必须带结构化输出参数");
                assertTrue(requestBody.contains("\"model\":\"mimo-v2.6-flash\""));
                respond(exchange, status, body);
            }
        });
        server.start();
    }

    private static String chatResponse(String content) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode root = new ObjectMapper().createObjectNode();
            root.put("id", "chatcmpl-test");
            root.put("model", "mimo-v2.6-flash");
            com.fasterxml.jackson.databind.node.ArrayNode choices = root.putArray("choices");
            com.fasterxml.jackson.databind.node.ObjectNode choice = choices.addObject();
            com.fasterxml.jackson.databind.node.ObjectNode message = choice.putObject("message");
            message.put("role", "assistant");
            message.put("content", content);
            return root.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String readBody(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read;
        while ((read = in.read(chunk)) >= 0) {
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
