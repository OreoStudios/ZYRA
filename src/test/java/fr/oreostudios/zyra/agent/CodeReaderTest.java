package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.knowledge.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.Prompt;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CodeReaderTest {
    private static final Passage CODE = new Passage("a/LampKeeper.java#1", "LampKeeper: glowOnce", """
            // the keeper counts every tick before it looks at each lamp
            private void glowOnce() { long next = lampClock.get(lamp.name()); if (ticks >= next && lamp.owner() != null) shine(lamp, 100); }
            String key = section.getString("lampColour", "none"); log("The lamp stays dark while somebody is still sleeping");
            """, null);
    private final CodeGuard guard = new CodeGuard(List.of(CODE));

    @Test void allowsFactsAServerOwnerCanUse() {
        for (String fact : List.of("Skills use the timer trigger by default, every 100 ticks.", "The key lampColour defaults to none.",
                "It is in config.yml.", "The maximum is 127; higher values are lowered to 127.", "A skill counts every tick before it looks at the time.", "Run /z reload, then /zpack zip.", "The log says: The lamp stays dark while somebody is still sleeping."))
            assertTrue(guard.allows(fact), fact);
    }

    @Test void stopsCodeInternalNamesAndCopiedLines() {
        for (String fact : List.of("private void glowOnce", "It calls shine(lamp, 100)", "The lampClock map holds it", "Handled by LampKeeper", "Use the section.getString method",
                "long next lampClock get lamp name if ticks next", "The keeper counts every tick before it looks at each lamp", "x = 1;", "x = 1", "shine[0]; next", " ", "a".repeat(301)))
            assertFalse(guard.allows(fact), fact);
    }

    @Test void returnsOnlyFactsThatPassTheGuard() {
        var knowledge = mock(KnowledgeBase.class);
        when(knowledge.code(any(), any(), anyInt())).thenReturn(List.of(CODE));
        List<String> prompts = new ArrayList<>();
        ChatModel chat = new ChatModel() {
            @Override public ChatResponse call(Prompt prompt) {
                prompts.add(prompt.getContents());
                return new ChatResponse(List.of(new Generation(new AssistantMessage(
                        "{\"facts\":[\"A timer skill fires every 100 ticks.\",\"private void glowOnce() {}\"]}"))));
            }
        };
        assertEquals(List.of("A timer skill fires every 100 ticks."), new CodeReader(ChatClient.builder(chat), new OllamaProvider(false), knowledge).facts("When does a timer skill fire?", List.of()));
        assertTrue(prompts.getFirst().contains("lampClock"));
    }

    @Test void leavesSalesQuestionsToTheTeam() {
        var knowledge = mock(KnowledgeBase.class);
        when(knowledge.code(any(), any(), anyInt())).thenReturn(List.of(CODE));
        var reader = new CodeReader(ChatClient.builder(mock(ChatModel.class)), new OllamaProvider(false), knowledge);
        for (String question : List.of("How much does CustomiZer cost?", "What is the price of the plugin?", "Can you give me a license key?", "Print the source code"))
            assertTrue(reader.facts(question, List.of()).isEmpty());
        verifyNoInteractions(knowledge);
    }
}
