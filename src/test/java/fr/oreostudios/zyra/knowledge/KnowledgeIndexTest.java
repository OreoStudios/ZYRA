package fr.oreostudios.zyra.knowledge;

import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeIndexTest {
    private static Passage passage(String reference, String title, String text, float... vector) {
        return new Passage(reference, title, text, vector.length == 0 ? null : vector);
    }

    private final KnowledgeIndex index = new KnowledgeIndex(List.of(
            passage("furniture", "Furniture", "Use sit_height for chairs", 1, 0),
            passage("menus", "Menus", "Buttons open other menus", 0, 1),
            passage("fr", "Créatures", "Une créature évolue au niveau 10", .6f, .6f)));

    @Test void findsKeysPluralsAndAccents() {
        assertEquals("furniture", index.search(List.of("sit_height"), null, 1).getFirst().reference());
        assertEquals("furniture", index.search(List.of("height of a chair"), null, 1).getFirst().reference());
        assertEquals("fr", index.search(List.of("creature evolue"), null, 1).getFirst().reference());
        assertTrue(index.search(List.of("zzz"), null, 5).isEmpty());
    }

    @Test void vectorsFindWhatWordsMiss() {
        assertEquals("menus", index.search(List.of("zzz"), new float[]{0, 1}, 1).getFirst().reference());
        // A bundle embedded with another model must not break search.
        assertEquals("menus", index.search(List.of("button"), new float[]{1, 2, 3}, 1).getFirst().reference());
    }

    @Test void bundleRoundTripsAndDetectsTruncation(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("nested/bundle.gz");
        new KnowledgeBundle("1", null, List.of(passage("a", "A", "é\nline", .5f))).write(file);
        var read = KnowledgeBundle.read(file);
        assertEquals("é\nline", read.passages().getFirst().text());
        assertArrayEquals(new float[]{.5f}, read.passages().getFirst().vector());
        assertEquals("", read.embeddingModel());
        try (var out = new java.util.zip.GZIPOutputStream(Files.newOutputStream(file))) {
            out.write("{\"version\":\"1\",\"embeddingModel\":\"\",\"passages\":2}\n".getBytes());
        }
        assertThrows(java.io.IOException.class, () -> KnowledgeBundle.read(file));
    }
}
