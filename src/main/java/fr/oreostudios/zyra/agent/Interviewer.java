package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.assets.UploadedModel;
import java.util.*;
import org.slf4j.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.model.ModelOptionsUtils;

/** Decides whether enough is known to build, and otherwise asks for the rest. */
final class Interviewer {
    private static final Logger LOG = LoggerFactory.getLogger(Interviewer.class);
    /** People came for a pack, not for a form. */
    static final int MAX_ROUNDS = 3;
    private static final String SCHEMA = """
            {"type": "object", "required": ["ready", "brief", "message"], "properties": {
              "ready": {"type": "boolean"},
              "brief": {"type": "string", "maxLength": 1500},
              "message": {"type": "string", "maxLength": 1200}}}
            """;

    /** @param brief everything decided so far
     *  @param message the questions, empty when ready */
    record Result(boolean ready, String brief, String message) {}

    private final ChatClient client;
    private final BeanOutputConverter<Result> results = new BeanOutputConverter<>(Result.class);

    Interviewer(ChatClient.Builder builder, ModelProvider models) {
        this.client = builder.clone().defaultSystem(ZyraPersonality.INTERVIEWER)
                .defaultOptions(models.json("interview", ModelOptionsUtils.jsonToMap(SCHEMA), 900)).build();
    }

    /** @param rounds how often ZYRA already asked */
    Result next(List<Message> history, String question, List<UploadedModel> models, int rounds, String language) {
        var messages = new ArrayList<>(history);
        messages.add(new UserMessage((models.isEmpty() ? "" : "MODELS\n" + String.join("\n", models.stream().map(UploadedModel::describe).toList()) + "\n\n")
                + "MESSAGE\n" + question + "\n\n(Write \"message\" in " + (language == null ? "the language of the MESSAGE" : language) + "."
                + (rounds >= MAX_ROUNDS ? " You asked often enough: set ready to true and decide the rest yourself." : "") + ")"));
        try {
            var result = results.convert(Objects.requireNonNullElse(client.prompt().messages(messages).call().content(), ""));
            if (result != null && (result.ready() || rounds >= MAX_ROUNDS || result.message() == null || result.message().isBlank()))
                return new Result(true, Objects.requireNonNullElse(result.brief(), ""), "");
            if (result != null) return result;
        } catch (RuntimeException e) {
            LOG.warn("No interview for this request: {}", e.getMessage());
        }
        return new Result(true, "", "");
    }
}
