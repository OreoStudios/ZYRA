package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.diagnostics.LogReader;
import fr.oreostudios.zyra.generation.PackStore;
import fr.oreostudios.zyra.knowledge.KnowledgeBase;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.model.ModelOptionsUtils;
import org.springframework.ai.tool.execution.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Service;

/** One question: plan it, then either build a pack or answer from the knowledge base. */
@Service
@Profile("ai")
class AgentService {
    private static final Logger LOG = LoggerFactory.getLogger(AgentService.class);
    private static final int MAX_HISTORY = 6, MAX_REMEMBERED = 4000, WAIT_SECONDS = 60, MAX_ANSWER = 1500;

    private static final String MISSING = "NOT_IN_DOCS";

    record Reply(String message, UUID conversationId, List<String> sources, PackStore.Stored pack) {}
    record Plan(String language, String topic, boolean build, String question, List<String> keywords) {}

    /** Closed lists and short words: an open-ended schema lets small models ramble until the answer is cut off. */
    private static final String PLAN_SCHEMA = """
            {"type": "object", "required": ["language", "topic", "build", "question", "keywords"], "properties": {
              "language": {"type": "string", "enum": ["English", "French", "Spanish", "Portuguese", "German", "Italian", "Dutch",
                "Polish", "Russian", "Turkish", "Arabic", "Chinese", "Japanese", "Korean", "Other"]},
              "topic": {"type": "string", "enum": ["customizer", "unrelated", "chat"]},
              "build": {"type": "boolean"},
              "question": {"type": "string", "maxLength": 200},
              "keywords": {"type": "array", "minItems": 2, "maxItems": 8, "items": {"type": "string", "maxLength": 30}}}}
            """;

    /** Fixed sentences: a refusal costs no second model call, and no clever message can talk it round. */
    private static final Map<String, String> ONLY_CUSTOMIZER = Map.of(
            "French", "Je réponds seulement aux questions sur CustomiZer : objets, armures, meubles, menus, créatures, packs et erreurs du serveur.",
            "Spanish", "Solo respondo preguntas sobre CustomiZer: objetos, armaduras, muebles, menús, criaturas, packs y errores del servidor.",
            "German", "Ich beantworte nur Fragen zu CustomiZer: Items, Rüstungen, Möbel, Menüs, Kreaturen, Packs und Serverfehler.");
    static final String ONLY_CUSTOMIZER_ENGLISH = "I only help with CustomiZer: items, armor, furniture, menus, creatures, packs and server errors.";

    static final class BusyException extends RuntimeException {}

    private final ChatClient client;
    private final ChatClient planner;
    private final ModelProvider models;
    private final PackDesigner designer;
    private final CodeReader codeReader;
    private final BeanOutputConverter<Plan> plans = new BeanOutputConverter<>(Plan.class);
    private final KnowledgeBase knowledge;
    private final PackStore packs;
    private final Semaphore slots;
    private final ConversationMemory memory = new ConversationMemory();

    AgentService(ChatClient.Builder builder, ModelProvider models, KnowledgeBase knowledge, PackStore packs, @Value("${zyra.agent.parallel}") int parallel) {
        this.models = models;
        this.client = builder.clone().defaultSystem(ZyraPersonality.SYSTEM.formatted(knowledge.version())).defaultOptions(models.text(MAX_ANSWER)).build();
        this.planner = builder.clone().defaultSystem(ZyraPersonality.PLANNER).defaultOptions(
                models.json("plan", ModelOptionsUtils.jsonToMap(PLAN_SCHEMA), 300)).build();
        this.designer = new PackDesigner(builder, models);
        this.codeReader = new CodeReader(builder, models, knowledge);
        this.knowledge = knowledge;
        this.packs = packs;
        this.slots = new Semaphore(parallel, true);
    }

    Reply ask(UUID owner, UUID conversation, String question) throws IOException, InterruptedException {
        return chat(owner, conversation, question, null).orElseThrow();
    }

    /** Empty when the message is small talk. accepted runs before the slow part; null answers every message. */
    Optional<Reply> chat(UUID owner, UUID conversation, String question, Runnable accepted) throws IOException, InterruptedException {
        var session = new ConversationMemory.Session(owner, conversation == null ? UUID.randomUUID() : conversation);
        if (!slots.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS)) throw new BusyException();
        try {
            var history = memory.history(session);
            UUID current = history.isEmpty() ? null : history.getLast().pack();
            boolean log = LogReader.isLog(question);
            Plan plan = plan(log ? describe(question) : question, history);
            if (accepted != null) {
                if (!log && "chat".equals(plan.topic())) return Optional.empty();
                accepted.run();
            }
            // Not remembered: a refused message must not become the context of the next one.
            if (!log && ("unrelated".equals(plan.topic()) || "chat".equals(plan.topic()))) {
                String refusal = plan.language() == null ? ONLY_CUSTOMIZER_ENGLISH : ONLY_CUSTOMIZER.getOrDefault(plan.language(), ONLY_CUSTOMIZER_ENGLISH);
                return Optional.of(new Reply(refusal, session.conversation(), List.of(), null));
            }
            Set<String> sources = new LinkedHashSet<>();
            PackStore.Stored created = null;
            String answer;
            if (plan.build() && !log) {
                String currentSpec = current == null ? null : packs.spec(owner, current).orElse(null);
                var design = designer.design(messages(history), question + namesIn(plan), currentSpec);
                if (design.spec() != null) created = packs.save(owner, design.spec(), design.result().zip());
                answer = present(question, plan, design);
            } else {
                answer = answer(question, log, plan, history, sources);
            }
            memory.append(session, new ConversationMemory.Turn(cut(question), cut(answer), created == null ? current : created.id()));
            return Optional.of(new Reply(answer, session.conversation(), List.copyOf(sources), created));
        } finally {
            slots.release();
        }
    }

    /** Without a plan the question is still answered, only with a weaker search. */
    private Plan plan(String question, List<ConversationMemory.Turn> history) {
        String context = history.isEmpty() ? "" : "PREVIOUS MESSAGE\n" + cut(history.getLast().question()) + "\n\n";
        try {
            Plan plan = plans.convert(planner.prompt().messages(new UserMessage(context + "MESSAGE\n" + question)).call().content());
            if (plan != null) return new Plan("Other".equals(plan.language()) ? null : plan.language(), plan.topic(), plan.build(), plan.question(),
                    Objects.requireNonNullElse(plan.keywords(), List.of()));
        } catch (RuntimeException e) {
            LOG.warn("No plan for this question: {}", e.getMessage());
        }
        return new Plan(null, null, false, null, List.of());
    }

    private String answer(String question, boolean log, Plan plan, List<ConversationMemory.Turn> history, Set<String> sources) {
        String words = log ? String.join("\n", LogReader.problems(question)) : question;
        List<String> queries = new ArrayList<>();
        // The documentation is in English: the words of a French question would only match by accident.
        if (log || plan.keywords().isEmpty() || "English".equals(plan.language())) queries.add(words);
        if (!plan.keywords().isEmpty()) queries.add(String.join(" ", plan.keywords()));
        String found = "KNOWLEDGE\n" + AgentTools.format(knowledge.search(words, queries, models.passages()), sources);
        String asked = "USER MESSAGE\n" + (log ? describe(question) : question);
        boolean readable = knowledge.hasCode() && plan.question() != null && !plan.question().isBlank();
        if (readable) {
            String answer = say(history, found + asked + replyIn(plan) + "\n(If the KNOWLEDGE does not contain the exact answer, reply only "
                    + MISSING + ".)", sources);
            if (!answer.contains(MISSING)) return answer;
            // The documentation is quicker and easier to read right, so the code only fills its gaps.
            var facts = codeReader.facts(plan.question(), plan.keywords());
            if (!facts.isEmpty()) {
                sources.add("CustomiZer source code");
                found += "[Read from the source code]\n- " + String.join("\n- ", facts) + "\n\n";
            }
        }
        return say(history, found + asked + replyIn(plan), sources);
    }

    private String say(List<ConversationMemory.Turn> history, String prompt, Set<String> sources) {
        var messages = messages(history);
        messages.add(new UserMessage(prompt));
        var request = client.prompt().messages(messages);
        if (models.tools()) request = request.tools(new AgentTools(knowledge, sources));
        return orElse(request.call().content(),
                "I could not find an answer. Please try to describe the problem in other words.");
    }

    /** The facts come from the build, the model only words them in the user's language. */
    private String present(String question, Plan plan, PackDesigner.Design design) {
        String facts;
        if (design.spec() == null) {
            facts = "No pack was created. Remaining problems:\n- " + String.join("\n- ", design.problems())
                    + "\nApologise in two sentences without file names and suggest asking for fewer things at once.";
        } else {
            var result = design.result();
            facts = "Everything in the user message is done: this is the finished pack " + result.id() + ", with any requested change already applied."
                    + " It passed the format check and was not tested on a server.\nContents: "
                    + PackSummary.of(design.spec()) + "\nThe application shows a download button, do not write a link."
                    + (result.placeholders().isEmpty() ? "" : "\nPlain placeholder art to replace with their own: " + String.join(", ", result.placeholders()))
                    + "\nInstall: 1. unzip into plugins/CustomiZer/packs/ 2. run /cz pack validate " + result.id()
                    + " 3. restart the server 4. build the resource pack with /zpack zip"
                    + "\nTell the user what is in it and how to install it, in at most 12 lines. Add nothing that is not listed here.";
        }
        return orElse(client.prompt().messages(new UserMessage("BUILD RESULT\n" + facts + "\n\nUSER MESSAGE\n" + question + replyIn(plan))).call().content(),
                design.spec() == null ? "I could not build this pack." : "Your pack " + design.result().id() + " is ready.");
    }

    private static String namesIn(Plan plan) {
        return plan.language() == null ? "" : "\n\n(Write names in " + plan.language() + ".)";
    }

    private static String replyIn(Plan plan) {
        return "\n\n(Write your reply in " + (plan.language() == null ? "the language of the user message" : plan.language()) + ".)";
    }

    /** What the user wrote around a pasted log, then the lines that matter. */
    private static String describe(String log) {
        String words = String.join(" ", log.lines().filter(l -> !l.isBlank() && !l.matches("\\s*(\\[|at |\\.\\.\\. |Caused by|[\\w.$]+(Exception|Error)).*")).limit(5).toList());
        var problems = LogReader.problems(log);
        return cut(words) + "\nServer log, relevant lines:\n" + (problems.isEmpty() ? "(no warnings or errors)" : String.join("\n", problems));
    }

    private static List<Message> messages(List<ConversationMemory.Turn> history) {
        List<Message> messages = new ArrayList<>();
        for (var turn : history.subList(Math.max(0, history.size() - MAX_HISTORY), history.size())) {
            messages.add(new UserMessage(turn.question()));
            messages.add(new AssistantMessage(turn.answer()));
        }
        return messages;
    }

    private static String orElse(String answer, String fallback) {
        return answer == null || answer.isBlank() ? fallback : answer.strip();
    }

    private static String cut(String text) {
        return text.length() <= MAX_REMEMBERED ? text : text.substring(0, MAX_REMEMBERED);
    }

    @Configuration
    @Profile("ai")
    static class Tools {
        /** Bad arguments go back to the model to correct. A runaway loop ends the request. */
        @Bean ToolExecutionExceptionProcessor toolErrors() {
            return DefaultToolExecutionExceptionProcessor.builder().rethrowExceptions(List.of(AgentTools.RunawayException.class)).build();
        }
    }
}
