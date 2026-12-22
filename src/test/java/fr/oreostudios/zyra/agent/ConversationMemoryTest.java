package fr.oreostudios.zyra.agent;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ConversationMemoryTest {
    private final ConversationMemory memory = new ConversationMemory();

    @Test
    void isolatesCustomersAndSupportsReset() {
        UUID conversation = UUID.randomUUID();
        var first = new ConversationMemory.Session(UUID.randomUUID(), conversation);
        var second = new ConversationMemory.Session(UUID.randomUUID(), conversation);
        memory.append(first, new ConversationMemory.Turn("dragon", "suggestion", null));
        assertEquals(1, memory.history(first).size());
        assertTrue(memory.history(second).isEmpty());
        memory.reset(first);
        assertTrue(memory.history(first).isEmpty());
    }

    @Test
    void retainsOnlyRecentTurns() {
        var session = new ConversationMemory.Session(UUID.randomUUID(), UUID.randomUUID());
        for (int i = 0; i < 15; i++)
            memory.append(session, new ConversationMemory.Turn("question " + i, "answer", null));
        assertEquals(12, memory.history(session).size());
        assertEquals("question 3", memory.history(session).getFirst().question());
    }

    @Test
    void rejectsOversizedTurns() {
        assertThrows(IllegalArgumentException.class,
                () -> new ConversationMemory.Turn("x".repeat(8001), "answer", null));
    }

    @Test
    void evictsOldSessions() {
        var first = new ConversationMemory.Session(UUID.randomUUID(), UUID.randomUUID());
        var turn = new ConversationMemory.Turn("question", "answer", null);
        memory.append(first, turn);
        for (int i = 0; i < 1000; i++)
            memory.append(new ConversationMemory.Session(UUID.randomUUID(), UUID.randomUUID()), turn);
        assertTrue(memory.history(first).isEmpty());
    }
}
