package fr.oreostudios.zyra.generation;

import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.constructor.SafeConstructor;

public final class PackValidator {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_FILES = 128;
    private static final Pattern PATH = Pattern.compile("(?:[a-zA-Z0-9_-]+/)*[a-zA-Z0-9_-]+\\.ya?ml");

    public record Issue(String path, String code) {}
    public record Report(List<Issue> issues) {
        public Report { issues = List.copyOf(issues); }
        public boolean valid() { return issues.isEmpty(); }
    }

    public Report validate(byte[] archive) {
        List<Issue> issues = new ArrayList<>();
        if (archive.length > MAX_BYTES + 65536) return new Report(List.of(new Issue("", "ARCHIVE_LIMIT")));
        Set<String> names = new HashSet<>();
        int count = 0;
        int total = 0;
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(0);
        options.setNestingDepthLimit(50);
        options.setCodePointLimit(MAX_BYTES);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_FILES) {
                    issues.add(new Issue("", "FILE_LIMIT"));
                    break;
                }
                String name = entry.getName();
                if (name.length() > 240 || !PATH.matcher(name).matches() || entry.isDirectory()) {
                    issues.add(new Issue("", "UNSAFE_PATH"));
                    break;
                }
                if (!names.add(name.toLowerCase(Locale.ROOT))) {
                    issues.add(new Issue(name, "DUPLICATE_PATH"));
                    break;
                }
                byte[] content = zip.readNBytes(MAX_BYTES - total + 1);
                total += content.length;
                if (total > MAX_BYTES) {
                    issues.add(new Issue(name, "CONTENT_LIMIT"));
                    break;
                }
                try {
                    if (!(yaml.load(new ByteArrayInputStream(content)) instanceof Map<?, ?>))
                        issues.add(new Issue(name, "EXPECTED_MAPPING"));
                } catch (RuntimeException e) {
                    issues.add(new Issue(name, "INVALID_YAML"));
                }
                zip.closeEntry();
            }
        } catch (IOException | IllegalArgumentException e) {
            issues.add(new Issue("", "INVALID_ARCHIVE"));
        }
        if (count == 0) issues.add(new Issue("", "EMPTY_ARCHIVE"));
        return new Report(issues);
    }

    public byte[] rebuild(String version, Collection<PackGenerator.Template> trustedCatalog,
                          List<String> approvedIds) throws IOException {
        byte[] replacement = new PackGenerator().generate(version, trustedCatalog, approvedIds);
        if (!validate(replacement).valid()) throw new IOException("Approved rebuild failed validation");
        return replacement;
    }
}
