package fr.oreostudios.zyra.knowledge;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeBaseTest {
    @TempDir Path data;

    private KnowledgeBase open(String provider) throws Exception {
        return new KnowledgeBase(data.resolve("docs.gz"), data.resolve("code.gz"), provider, null);
    }

    @Test void neverLoadsTheSourceForAHostedModel() throws Exception {
        new KnowledgeBundle("1", "", List.of(new Passage("g#1", "Guide", "docs", null))).write(data.resolve("docs.gz"));
        new KnowledgeBundle("1", "", List.of(new Passage("A.java#1", "A", "int secret;", null))).write(data.resolve("code.gz"));
        assertTrue(open("ollama").hasCode());
        assertFalse(open("openai").hasCode());
        assertTrue(open("openai").code(List.of("secret"), 5).isEmpty());
    }

    @Test void ignoresTheSourceOfAnotherVersion() throws Exception {
        new KnowledgeBundle("2", "", List.of(new Passage("g#1", "Guide", "docs", null))).write(data.resolve("docs.gz"));
        new KnowledgeBundle("1", "", List.of(new Passage("A.java#1", "A", "int secret;", null))).write(data.resolve("code.gz"));
        assertFalse(open("ollama").hasCode());
    }
}
