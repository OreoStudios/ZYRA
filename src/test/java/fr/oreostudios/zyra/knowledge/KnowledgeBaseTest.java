package fr.oreostudios.zyra.knowledge;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeBaseTest {
    @TempDir Path data;

    private KnowledgeBase open(String provider, boolean sendSource) throws Exception {
        return new KnowledgeBase(data.resolve("docs.gz"), data.resolve("code.gz"), provider, sendSource, null);
    }

    @Test void sendsTheSourceToAHostedModelOnlyWhenAllowed() throws Exception {
        new KnowledgeBundle("1", "", List.of(new Passage("g#1", "Guide", "docs", null))).write(data.resolve("docs.gz"));
        new KnowledgeBundle("1", "", List.of(new Passage("A.java#1", "A", "int secret;", null))).write(data.resolve("code.gz"));
        assertTrue(open("ollama", false).hasCode());
        assertTrue(open("openai", true).hasCode());
        assertFalse(open("openai", false).hasCode());
        assertTrue(open("openai", false).code("secret", List.of("secret"), 5).isEmpty());
    }

    @Test void ignoresTheSourceOfAnotherVersion() throws Exception {
        new KnowledgeBundle("2", "", List.of(new Passage("g#1", "Guide", "docs", null))).write(data.resolve("docs.gz"));
        new KnowledgeBundle("1", "", List.of(new Passage("A.java#1", "A", "int secret;", null))).write(data.resolve("code.gz"));
        assertFalse(open("ollama", true).hasCode());
    }
}
