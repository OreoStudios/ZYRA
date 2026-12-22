package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.knowledge.*;
import java.util.*;
import java.util.regex.Pattern;
import org.slf4j.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.model.ModelOptionsUtils;

/**
 * Reads the private source for one question. This model call never sees the user's message or the conversation, and the
 * call that answers the user never sees code: only the short facts that pass {@link CodeGuard} go from one to the other.
 */
class CodeReader {
    private static final Logger LOG = LoggerFactory.getLogger(CodeReader.class);
    /** Sales and licences are for the team, and the code would only answer with something that sounds alike. */
    private static final Pattern NOT_FOR_CODE = Pattern.compile(
            "(?i)licen[cs]e|refund|purchas|\\bbuy|source code|\\b(?:cost|price)s? (?:of |for )?(?:the )?(?:plugin|customizer)|(?:plugin|customizer) (?:cost|price)");
    private static final String SCHEMA = """
            {"type": "object", "required": ["facts"], "properties": {
              "facts": {"type": "array", "maxItems": 6, "items": {"type": "string", "maxLength": 260}}}}
            """;

    record Facts(List<String> facts) {}

    private final ChatClient client;
    private final KnowledgeBase knowledge;
    private final int passages;
    private final BeanOutputConverter<Facts> converter = new BeanOutputConverter<>(Facts.class);

    CodeReader(ChatClient.Builder builder, ModelProvider models, KnowledgeBase knowledge) {
        this.client = builder.clone().defaultSystem(ZyraPersonality.CODE_READER).defaultOptions(
                models.json("facts", ModelOptionsUtils.jsonToMap(SCHEMA), 700)).build();
        this.knowledge = knowledge;
        this.passages = models.codePassages();
    }

    /** The documentation can still answer when this fails, so it never ends the request. */
    List<String> facts(String question, List<String> keywords) {
        if (NOT_FOR_CODE.matcher(question).find()) return List.of();
        var code = knowledge.code(question, keywords.isEmpty() ? List.of(question) : List.of(question, String.join(" ", keywords)), passages);
        if (code.isEmpty()) return List.of();
        var prompt = new StringBuilder("CODE\n");
        for (var passage : code) prompt.append("// ").append(passage.title()).append('\n').append(passage.text()).append("\n\n");
        prompt.append("QUESTION\n").append(question);
        try {
            var read = converter.convert(client.prompt().messages(new org.springframework.ai.chat.messages.UserMessage(prompt.toString())).call().content());
            if (read == null || read.facts() == null) return List.of();
            var guard = new CodeGuard(code);
            var allowed = read.facts().stream().filter(guard::allows).toList();
            LOG.debug("Question: {}\nCode: {}\nFacts: {}\nAllowed: {}", question, code.stream().map(Passage::title).toList(), read.facts(), allowed);
            return allowed;
        } catch (RuntimeException e) {
            LOG.warn("Could not read the code for this question: {}", e.getMessage());
            return List.of();
        }
    }
}
