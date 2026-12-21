package fr.oreostudios.zyra.knowledge;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeRetrieverTest {
    private final KnowledgeRetriever retriever = new KnowledgeRetriever();

    @Test
    void ranksMatchesWithinRequestedVersion() {
        var corpus = List.of(
                new KnowledgeRetriever.ApprovedDocument("old", "1", "dragon animation"),
                new KnowledgeRetriever.ApprovedDocument("partial", "2", "dragon"),
                new KnowledgeRetriever.ApprovedDocument("best", "2", "dragon animation"),
                new KnowledgeRetriever.ApprovedDocument("unrelated", "2", "menu"));
        var matches = retriever.retrieve(corpus, "dragon animation", "2", 5);
        assertEquals(List.of("best", "partial"), matches.stream()
                .map(match -> match.document().reference()).toList());
        assertEquals(1.0, matches.getFirst().score());
    }

    @Test
    void neverFallsBackToAnotherVersion() {
        var corpus = List.of(new KnowledgeRetriever.ApprovedDocument("old", "1", "dragon"));
        assertTrue(retriever.retrieve(corpus, "dragon", "2", 5).isEmpty());
    }

    @Test
    void rejectsUnboundedResults() {
        assertThrows(IllegalArgumentException.class,
                () -> retriever.retrieve(List.of(), "dragon", "2", 100));
    }
}
