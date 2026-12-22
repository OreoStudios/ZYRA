package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.knowledge.*;
import java.util.*;
import org.springframework.ai.tool.annotation.*;

/** The tools for one question, recording which sources were really consulted. */
class AgentTools {
    /** Small models can repeat a call forever. Past this they are told to answer, then cut off. */
    private static final int SOFT_LIMIT = 4, HARD_LIMIT = 8;

    static final class RunawayException extends RuntimeException {
        RunawayException() {
            super("The model kept calling tools");
        }
    }

    private final KnowledgeBase knowledge;
    private final Set<String> sources;
    private int calls;

    AgentTools(KnowledgeBase knowledge, Set<String> sources) {
        this.knowledge = knowledge;
        this.sources = sources;
    }

    @Tool(description = "Search the CustomiZer documentation, example packs, configuration keys and messages. Use short English keywords.")
    String searchKnowledge(@ToolParam(description = "Keywords, for example: furniture sit_height") String query) {
        if (++calls > HARD_LIMIT) throw new RunawayException();
        if (calls > SOFT_LIMIT) return "Search limit reached. Answer with what you have.";
        var found = knowledge.search(query, List.of(query == null ? "" : query), 4);
        return found.isEmpty() ? "Nothing found." : format(found, sources);
    }

    static String format(List<Passage> passages, Set<String> sources) {
        var text = new StringBuilder();
        for (var passage : passages) {
            sources.add(passage.title());
            text.append("[").append(passage.reference()).append("] ").append(passage.title()).append('\n').append(passage.text()).append("\n\n");
        }
        return text.toString();
    }
}
