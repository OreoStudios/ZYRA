package fr.oreostudios.zyra.ingestion;

import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Stream;

public final class SourceIndexer {
    private static final Set<String> EXTENSIONS = Set.of("java", "yaml", "yml", "json", "md", "html");
    private static final Set<String> EXCLUDED = Set.of("target", "build", "node_modules", "secrets", "credentials");
    private static final int MAX_BYTES = 512 * 1024;
    private static final int MAX_FILES = 20000;

    public List<SourceDocument> scan(Path root, String revision) throws IOException {
        if (revision == null || revision.isBlank()) throw new IllegalArgumentException("Revision required");
        Path base = root.toRealPath();
        List<SourceDocument> documents = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(base)) {
            var iterator = paths.iterator();
            while (iterator.hasNext()) {
                Path path = iterator.next();
                Path relative = base.relativize(path);
                if (!allowed(relative) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
                if (Files.size(path) > MAX_BYTES) continue;
                if (documents.size() >= MAX_FILES) throw new IOException("Source file limit exceeded");
                byte[] bytes;
                try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                    bytes = input.readNBytes(MAX_BYTES + 1);
                }
                if (bytes.length > MAX_BYTES) continue;
                documents.add(new SourceDocument(relative.toString().replace('\\', '/'), revision,
                        digest(bytes), new String(bytes, StandardCharsets.UTF_8)));
            }
        }
        return documents.stream().sorted(Comparator.comparing(SourceDocument::path)).toList();
    }

    private boolean allowed(Path path) {
        for (Path segment : path) {
            String name = segment.toString().toLowerCase(Locale.ROOT);
            if (name.startsWith(".") || EXCLUDED.contains(name) || name.contains("secret")
                    || name.contains("credential") || name.contains("password")) return false;
        }
        if (path.getFileName() == null) return false;
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && EXTENSIONS.contains(name.substring(dot + 1));
    }

    private String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record SourceDocument(String path, String revision, String sha256, String content) {}
}
