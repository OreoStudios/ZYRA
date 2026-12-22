package fr.oreostudios.zyra.agent;

import java.util.*;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.*;
import org.springframework.ai.openai.api.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.client.RestClient;

/**
 * OpenAI through the chat completions API. Current models refuse tools there or refuse them together with reasoning,
 * and they refuse a temperature while reasoning, so neither is ever sent.
 */
@Configuration
@Profile("ai")
@ConditionalOnProperty(name = "zyra.model.provider", havingValue = "openai")
class OpenAiProvider implements ModelProvider {
    /** Reasoning counts as output. Without room for it the visible answer would be cut off or empty. */
    private static final int REASONING_ROOM = 4000;
    private final String effort;

    OpenAiProvider(@Value("${zyra.model.openai.effort}") String effort) {
        this.effort = effort;
    }

    @Bean ChatModel openAiChatModel(@Value("${zyra.model.openai.api-key}") String key, @Value("${zyra.model.openai.name}") String model,
                                    @Value("${zyra.model.openai.base-url}") String url, RestClient.Builder http, RetryTemplate retry) {
        if (key.isBlank()) throw new IllegalStateException("ZYRA_PROVIDER is openai but OPENAI_API_KEY is empty");
        return OpenAiChatModel.builder()
                .openAiApi(OpenAiApi.builder().baseUrl(url).apiKey(key.strip()).restClientBuilder(http).build())
                .defaultOptions(OpenAiChatOptions.builder().model(model).store(false).build())
                .retryTemplate(retry).build();
    }

    @Override public ChatOptions text(int maxTokens) {
        return options(maxTokens).build();
    }

    @Override public ChatOptions json(String name, Map<String, Object> schema, int maxTokens) {
        return options(maxTokens).responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_SCHEMA)
                .jsonSchema(ResponseFormat.JsonSchema.builder().name(name).schema(strict(schema)).strict(true).build()).build()).build();
    }

    private OpenAiChatOptions.Builder options(int maxTokens) {
        return OpenAiChatOptions.builder().store(false).reasoningEffort(effort)
                .maxCompletionTokens("none".equals(effort) ? maxTokens : maxTokens + REASONING_ROOM);
    }

    @Override public boolean tools() {
        return false;
    }

    /** Strict mode wants every field listed as required. A field that may be left out becomes one that may be null. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> strict(Map<String, Object> schema) {
        var result = new LinkedHashMap<>(schema);
        result.remove("$schema");
        result.remove("format");
        if (schema.get("items") instanceof Map<?, ?> items) result.put("items", strict((Map<String, Object>) items));
        if (schema.get("properties") instanceof Map<?, ?> properties) {
            var required = (Collection<String>) schema.getOrDefault("required", List.of());
            var fields = new LinkedHashMap<String, Object>();
            properties.forEach((name, field) -> {
                var strict = strict((Map<String, Object>) field);
                fields.put((String) name, required.contains(name) ? strict : nullable(strict));
            });
            result.put("properties", fields);
            result.put("required", List.copyOf(fields.keySet()));
            result.put("additionalProperties", false);
        }
        return result;
    }

    private static Map<String, Object> nullable(Map<String, Object> field) {
        field.put("type", List.of(field.get("type"), "null"));
        if (field.get("enum") instanceof Collection<?> values) {
            var all = new ArrayList<Object>(values);
            all.add(null);
            field.put("enum", all);
        }
        return field;
    }
}
