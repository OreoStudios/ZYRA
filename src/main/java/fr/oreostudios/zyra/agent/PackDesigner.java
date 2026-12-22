package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.assets.UploadedModel;
import fr.oreostudios.zyra.generation.*;
import java.lang.reflect.*;
import java.util.*;
import org.slf4j.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.model.ModelOptionsUtils;
import org.springframework.ai.util.json.schema.JsonSchemaGenerator;

/**
 * Asks the model for a {@link PackSpec} under a JSON schema that is enforced while generating.
 * Free tool calls with nested arguments fail too often on models that fit a normal server.
 */
final class PackDesigner {
    private static final Logger LOG = LoggerFactory.getLogger(PackDesigner.class);
    private static final int ATTEMPTS = 3, MAX_TOKENS = 4000, MAX_LIST = 16, MAX_TEXT = 160;

    /** @param spec null when no attempt produced a valid pack */
    record Design(PackSpec spec, PackBuilder.Result result, List<String> problems) {}

    private final ChatClient client;
    private final BeanOutputConverter<PackSpec> converter = new BeanOutputConverter<>(PackSpec.class);
    private final PackBuilder builder = new PackBuilder();

    PackDesigner(ChatClient.Builder builder, ModelProvider models) {
        this.client = builder.clone().defaultSystem(ZyraPersonality.DESIGNER + ModelOptionsUtils.toJsonString(schema()))
                .defaultOptions(models.json("pack", schema(), MAX_TOKENS)).build();
    }

    /**
     * The schema of {@link PackSpec} with two additions. Lists and texts get an upper limit, because a small model can
     * append to one list until the request times out. Fields keep the order of the record, because the model writes
     * them in schema order and has to define an item before it can refer to it.
     */
    static Map<String, Object> schema() {
        return prepare(ModelOptionsUtils.jsonToMap(JsonSchemaGenerator.generateForType(PackSpec.class)), PackSpec.class);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> prepare(Map<String, Object> schema, Type type) {
        var result = new LinkedHashMap<>(schema);
        if ("array".equals(schema.get("type"))) {
            result.put("maxItems", MAX_LIST);
            result.put("items", prepare((Map<String, Object>) schema.get("items"), ((ParameterizedType) type).getActualTypeArguments()[0]));
        } else if ("object".equals(schema.get("type"))) {
            var properties = new LinkedHashMap<String, Object>();
            for (var field : ((Class<?>) type).getRecordComponents())
                properties.put(field.getName(), prepare(((Map<String, Map<String, Object>>) schema.get("properties")).get(field.getName()), field.getGenericType()));
            result.put("properties", properties);
        } else if ("string".equals(schema.get("type")) && !schema.containsKey("enum")) result.put("maxLength", MAX_TEXT);
        return result;
    }

    Design design(List<Message> history, String request, String currentSpec, List<UploadedModel> models) {
        List<Message> messages = new ArrayList<>(history);
        if (!models.isEmpty()) request = "MODELS\n" + String.join("\n", models.stream().map(UploadedModel::describe).toList()) + "\n\nREQUEST\n" + request;
        messages.add(new UserMessage((currentSpec == null ? "" : "CURRENT PACK\n" + currentSpec + "\n\n") + (models.isEmpty() ? "REQUEST\n" : "") + request));
        List<String> problems = List.of();
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            String answer = client.prompt().messages(messages).call().content();
            try {
                PackSpec spec = converter.convert(answer == null ? "" : answer);
                var result = builder.build(spec, models);
                boolean used = models.isEmpty() || currentSpec != null || spec.creatures().stream().anyMatch(c -> c.model() != null);
                if (result.valid() && used) return new Design(spec, result, List.of());
                problems = used ? result.problems() : List.of("no creature uses the uploaded model " + models.getFirst().file());
            } catch (RuntimeException e) {
                problems = List.of("the specification was not complete JSON");
            }
            LOG.info("Pack attempt {} rejected: {}", attempt + 1, problems);
            messages.add(new AssistantMessage(answer == null ? "" : answer));
            messages.add(new UserMessage("Correct these problems and return the complete specification again:\n- " + String.join("\n- ", problems)));
        }
        return new Design(null, null, problems);
    }
}
