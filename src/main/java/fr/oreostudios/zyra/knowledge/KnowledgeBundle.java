package fr.oreostudios.zyra.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * The private file that carries knowledge from the machine holding CustomiZer to the server running ZYRA.
 * A gzip of JSON lines: a header, then one passage per line. The server never needs the source checkout.
 */
public record KnowledgeBundle(String version, String embeddingModel, List<Passage> passages) {
    private static final ObjectMapper JSON = new ObjectMapper();

    private record Header(String version, String embeddingModel, int passages) {}

    public KnowledgeBundle {
        if (version == null || version.isBlank()) throw new IllegalArgumentException("Version required");
        embeddingModel = embeddingModel == null ? "" : embeddingModel;
        passages = List.copyOf(passages);
    }

    public void write(Path file) throws IOException {
        Path target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "bundle-", ".tmp");
        try {
            try (var out = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(temporary)), StandardCharsets.UTF_8))) {
                out.write(JSON.writeValueAsString(new Header(version, embeddingModel, passages.size())));
                out.write('\n');
                for (Passage passage : passages) {
                    out.write(JSON.writeValueAsString(passage));
                    out.write('\n');
                }
            }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static KnowledgeBundle read(Path file) throws IOException {
        try (var in = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(Files.newInputStream(file)), StandardCharsets.UTF_8))) {
            String first = in.readLine();
            if (first == null) throw new IOException("Empty knowledge bundle");
            Header header = JSON.readValue(first, Header.class);
            List<Passage> passages = new ArrayList<>();
            for (String line; (line = in.readLine()) != null; ) passages.add(JSON.readValue(line, Passage.class));
            if (passages.size() != header.passages()) throw new IOException("Truncated knowledge bundle");
            return new KnowledgeBundle(header.version(), header.embeddingModel(), passages);
        }
    }
}
