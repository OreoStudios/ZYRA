package fr.oreostudios.zyra.generation;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipInputStream;
import static org.junit.jupiter.api.Assertions.*;

class PackGeneratorTest {
    private final PackGenerator generator = new PackGenerator();

    @Test
    void packagesExactApprovedContent() throws Exception {
        var template = new PackGenerator.Template("example", "1", "examples/test.yml", "example: true");
        byte[] zip = generator.generate("1", List.of(template), List.of("example"));
        assertArrayEquals(zip, generator.generate("1", List.of(template), List.of("example")));
        try (var input = new ZipInputStream(new ByteArrayInputStream(zip))) {
            assertEquals("examples/test.yml", input.getNextEntry().getName());
            assertEquals("example: true", new String(input.readAllBytes(), StandardCharsets.UTF_8));
            assertNull(input.getNextEntry());
        }
    }

    @Test
    void rejectsUnknownOrWrongVersionTemplates() {
        var template = new PackGenerator.Template("example", "1", "test.yml", "example: true");
        assertThrows(IllegalArgumentException.class,
                () -> generator.generate("2", List.of(template), List.of("example")));
        assertThrows(IllegalArgumentException.class,
                () -> generator.generate("1", List.of(template), List.of("unknown")));
    }

    @Test
    void rejectsUnsafeAndDuplicatePaths() {
        assertThrows(IllegalArgumentException.class,
                () -> new PackGenerator.Template("x", "1", "../test.yml", "x: true"));
        var first = new PackGenerator.Template("a", "1", "test.yml", "x: true");
        var second = new PackGenerator.Template("b", "1", "TEST.yml", "x: false");
        assertThrows(IllegalArgumentException.class,
                () -> generator.generate("1", List.of(first, second), List.of("a", "b")));
    }
}
