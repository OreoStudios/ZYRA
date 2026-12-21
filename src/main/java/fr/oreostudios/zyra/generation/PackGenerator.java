package fr.oreostudios.zyra.generation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;

public final class PackGenerator {
    private static final Pattern PATH = Pattern.compile("[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*/[a-zA-Z0-9_-]+\\.ya?ml|[a-zA-Z0-9_-]+\\.ya?ml");
    private static final int MAX_FILES = 128;
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    public record Template(String id, String version, String path, String yaml) {
        public Template {
            Objects.requireNonNull(id);
            Objects.requireNonNull(version);
            Objects.requireNonNull(path);
            Objects.requireNonNull(yaml);
            if (id.isBlank() || version.isBlank() || !PATH.matcher(path).matches()
                    || path.length() > 240 || yaml.isBlank())
                throw new IllegalArgumentException("Invalid template");
        }
    }

    public byte[] generate(String version, Collection<Template> approvedCatalog,
                           List<String> requestedIds) throws IOException {
        if (version == null || version.isBlank() || requestedIds.isEmpty()
                || requestedIds.size() > MAX_FILES)
            throw new IllegalArgumentException("Invalid generation request");
        Map<String, Template> catalog = new HashMap<>();
        for (Template template : approvedCatalog) {
            if (version.equals(template.version()) && catalog.putIfAbsent(template.id(), template) != null)
                throw new IllegalArgumentException("Ambiguous template ID");
        }
        Map<String, byte[]> entries = new TreeMap<>();
        Set<String> normalizedPaths = new HashSet<>();
        long total = 0;
        for (String id : requestedIds) {
            Template template = catalog.get(id);
            if (template == null) throw new IllegalArgumentException("Unknown template for version");
            byte[] content = template.yaml().getBytes(StandardCharsets.UTF_8);
            total += content.length;
            if (total > MAX_BYTES) throw new IllegalArgumentException("Pack size limit exceeded");
            if (!normalizedPaths.add(template.path().toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Duplicate output path");
            entries.put(template.path(), content);
        }
        var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            for (var entry : entries.entrySet()) {
                var item = new ZipEntry(entry.getKey());
                item.setTime(0);
                zip.putNextEntry(item);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return output.toByteArray();
    }
}
