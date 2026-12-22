package fr.oreostudios.zyra.generation;

import fr.oreostudios.zyra.assets.UploadedModel;
import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Models customers sent, kept for a week so a conversation about them can go on. */
@Component
public class ModelStore {
    private static final int MAX_PER_OWNER = 10;
    private static final Duration KEPT = Duration.ofDays(7);
    private final Path root;

    public ModelStore(@Value("${zyra.packs.directory}") Path root) {
        this.root = root.toAbsolutePath();
    }

    public synchronized UUID save(UUID owner, UploadedModel model) throws IOException {
        Path folder = Files.createDirectories(root.resolve(owner.toString()));
        UUID id = UUID.randomUUID();
        Files.write(folder.resolve(id + ".bbmodel"), model.content());
        for (Path old : models(root)) if (Files.getLastModifiedTime(old).toInstant().isBefore(Instant.now().minus(KEPT))) Files.deleteIfExists(old);
        var own = models(folder).stream().sorted(Comparator.comparingLong(f -> f.toFile().lastModified())).toList();
        for (Path old : own.subList(0, Math.max(0, own.size() - MAX_PER_OWNER))) Files.deleteIfExists(old);
        return id;
    }

    public synchronized Optional<UploadedModel> load(UUID owner, UUID id, String file) throws IOException {
        Path path = root.resolve(owner.toString()).resolve(id + ".bbmodel");
        return Files.isRegularFile(path) ? Optional.of(UploadedModel.read(file, Files.readAllBytes(path))) : Optional.empty();
    }

    private static List<Path> models(Path folder) throws IOException {
        try (var files = Files.walk(folder, 2)) {
            return files.filter(f -> f.toString().endsWith(".bbmodel")).toList();
        }
    }
}
