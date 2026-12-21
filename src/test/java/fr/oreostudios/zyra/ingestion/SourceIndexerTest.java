package fr.oreostudios.zyra.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class SourceIndexerTest {
    @TempDir Path root;

    @Test
    void scansSupportedFilesAndExcludesSensitivePaths() throws Exception {
        Files.writeString(root.resolve("Example.java"), "class Example {}");
        Files.writeString(root.resolve("pack.yml"), "name: example");
        Files.writeString(root.resolve("credentials.json"), "{}");
        Files.writeString(root.resolve(".env"), "SECRET=value");
        Files.createDirectory(root.resolve("target"));
        Files.writeString(root.resolve("target/generated.java"), "class Generated {}");
        var documents = new SourceIndexer().scan(root, "revision-1");
        assertEquals(2, documents.size());
        assertEquals("Example.java", documents.getFirst().path());
        assertEquals("revision-1", documents.getFirst().revision());
        assertEquals(64, documents.getFirst().sha256().length());
    }

    @Test
    void rejectsMissingRevision() {
        assertThrows(IllegalArgumentException.class, () -> new SourceIndexer().scan(root, ""));
    }

    @Test
    void skipsOversizedFiles() throws Exception {
        Files.write(root.resolve("large.json"), new byte[600 * 1024]);
        assertTrue(new SourceIndexer().scan(root, "revision").isEmpty());
    }
}
