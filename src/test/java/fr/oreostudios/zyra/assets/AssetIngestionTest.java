package fr.oreostudios.zyra.assets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class AssetIngestionTest {
    @TempDir Path root;

    @Test
    void quarantinesAssetUnderGeneratedIdentifier() throws Exception {
        byte[] content = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var receipt = new AssetIngestion(root).ingest("dragon.bbmodel", new ByteArrayInputStream(content));
        assertEquals("bbmodel", receipt.extension());
        assertEquals(2, receipt.size());
        assertEquals(64, receipt.sha256().length());
        assertArrayEquals(content, Files.readAllBytes(root.resolve(receipt.id().toString())));
    }

    @Test
    void rejectsTraversalAndExecutableExtensions() throws Exception {
        var ingestion = new AssetIngestion(root);
        for (String name : new String[]{"../dragon.json", "folder\\dragon.json", "payload.exe"})
            assertThrows(IllegalArgumentException.class,
                    () -> ingestion.ingest(name, new ByteArrayInputStream(new byte[]{1})));
    }

    @Test
    void removesIncompleteUploads() throws Exception {
        var ingestion = new AssetIngestion(root);
        assertThrows(IOException.class, () -> ingestion.ingest("empty.zip", InputStream.nullInputStream()));
        try (var paths = Files.list(root)) {
            assertEquals(0, paths.count());
        }
    }

    @Test
    void rejectsOversizedUploads() throws Exception {
        var ingestion = new AssetIngestion(root);
        assertThrows(IOException.class, () -> ingestion.ingest("large.zip",
                new ByteArrayInputStream(new byte[25 * 1024 * 1024 + 1])));
        try (var paths = Files.list(root)) {
            assertEquals(0, paths.count());
        }
    }
}
