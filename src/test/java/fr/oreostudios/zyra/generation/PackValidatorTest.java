package fr.oreostudios.zyra.generation;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class PackValidatorTest {
    private final PackValidator validator = new PackValidator();

    private byte[] archive(String name, String content) throws IOException {
        var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return output.toByteArray();
    }

    @Test
    void acceptsMappingAndRejectsDuplicateKeys() throws Exception {
        assertTrue(validator.validate(archive("test.yml", "example: true")).valid());
        assertFalse(validator.validate(archive("test.yml", "example: true\nexample: false")).valid());
        assertFalse(validator.validate(archive("test.yml", "- example")).valid());
    }

    @Test
    void rejectsUnsafePathsAndEmptyArchives() throws Exception {
        assertFalse(validator.validate(archive("../test.yml", "example: true")).valid());
        assertFalse(validator.validate(new byte[0]).valid());
    }

    @Test
    void rebuildsOnlyFromApprovedTemplates() throws Exception {
        var template = new PackGenerator.Template("example", "1", "test.yml", "example: true");
        assertTrue(validator.validate(validator.rebuild("1", List.of(template), List.of("example"))).valid());
        assertThrows(IllegalArgumentException.class,
                () -> validator.rebuild("2", List.of(template), List.of("example")));
    }
}
