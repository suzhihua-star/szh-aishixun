package cn.njuit.ai.infrastructure.prompt;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 提示词版本注册表（AC-26）。
 *
 * <p>代码里只保留版本引用，提示词正文统一在 {@code docs/prompts/ai-business-prompts.md} 维护；
 * 调用前必须能解析出明确版本，否则拒绝调用。
 *
 * <p>实现来源：T074。
 */
@Component
public class PromptRegistry {

    private final ObjectMapper objectMapper;
    private final Map<String, PromptRef> refs = new LinkedHashMap<String, PromptRef>();
    private final Map<String, String> currentVersions = new LinkedHashMap<String, String>();

    public PromptRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void load() {
        try (InputStream in = new ClassPathResource("prompts/registry.json").getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            for (JsonNode node : root) {
                String id = node.path("promptId").asText();
                String version = node.path("version").asText();
                PromptRef ref = new PromptRef(id, version, node.path("bodyRef").asText());
                refs.put(ref.key(), ref);
                if (node.path("current").asBoolean(false)) {
                    currentVersions.put(id, version);
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("提示词注册表加载失败", ex);
        }
    }

    /** 按 id + 版本解析；版本为空视为缺少版本，直接拒绝调用。 */
    public PromptRef resolve(String promptId, String version) {
        if (promptId == null || promptId.trim().isEmpty()) {
            throw new IllegalArgumentException("PROMPT_ID_REQUIRED：缺少提示词编号");
        }
        if (version == null || version.trim().isEmpty()) {
            throw new IllegalArgumentException("PROMPT_VERSION_REQUIRED：调用必须声明提示词版本（AC-26）");
        }
        PromptRef ref = refs.get(promptId.trim() + "@" + version.trim());
        if (ref == null) {
            throw new IllegalArgumentException("PROMPT_VERSION_UNKNOWN：未登记的提示词版本 "
                    + promptId + "@" + version);
        }
        return ref;
    }

    /** 当前生效版本；抽取 Worker 未显式声明版本时用它，并把该版本写进结果。 */
    public String currentVersion(String promptId) {
        String version = currentVersions.get(promptId);
        if (version == null) {
            throw new IllegalArgumentException("PROMPT_VERSION_REQUIRED：提示词未登记当前版本 " + promptId);
        }
        return version;
    }

    public List<PromptRef> list(String promptId) {
        List<PromptRef> result = new ArrayList<PromptRef>();
        for (PromptRef ref : refs.values()) {
            if (promptId == null || ref.getPromptId().equals(promptId)) {
                result.add(ref);
            }
        }
        return result;
    }

    /** 提示词引用（正文在文档里，代码只拿版本与位置）。 */
    public static class PromptRef {
        private final String promptId;
        private final String version;
        private final String bodyRef;

        PromptRef(String promptId, String version, String bodyRef) {
            this.promptId = promptId;
            this.version = version;
            this.bodyRef = bodyRef;
        }

        public String getPromptId() {
            return promptId;
        }

        public String getVersion() {
            return version;
        }

        public String getBodyRef() {
            return bodyRef;
        }

        public String key() {
            return promptId + "@" + version;
        }

        public String stamp() {
            return promptId + "@" + version;
        }
    }
}
