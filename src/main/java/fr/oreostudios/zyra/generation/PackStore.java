package fr.oreostudios.zyra.generation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Finished packs, one folder per customer. Another customer's pack id is indistinguishable from a missing one. */
@Component
public class PackStore {
    private static final int MAX_PER_OWNER = 100;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Path root;

    public record Stored(UUID id, String name) {}

    public PackStore(@Value("${zyra.packs.directory}") Path root) {
        this.root = root.toAbsolutePath();
    }

    public synchronized Stored save(UUID owner, PackSpec spec, byte[] zip) throws IOException {
        Path folder = Files.createDirectories(root.resolve(owner.toString()));
        var stored = new Stored(UUID.randomUUID(), spec.id());
        Files.write(folder.resolve(stored.id() + ".zip"), zip);
        Files.write(folder.resolve(stored.id() + ".json"), JSON.writeValueAsBytes(spec));
        prune(folder);
        return stored;
    }

    public Optional<byte[]> zip(UUID owner, UUID id) throws IOException {
        Path file = root.resolve(owner.toString()).resolve(id + ".zip");
        return Files.isRegularFile(file) ? Optional.of(Files.readAllBytes(file)) : Optional.empty();
    }

    /** The specification a pack was built from, so "make the sword stronger" can start from it. */
    public Optional<String> spec(UUID owner, UUID id) throws IOException {
        Path file = root.resolve(owner.toString()).resolve(id + ".json");
        return Files.isRegularFile(file) ? Optional.of(Files.readString(file)) : Optional.empty();
    }

    private static void prune(Path folder) throws IOException {
        List<Path> zips;
        try (var files = Files.list(folder)) {
            zips = files.filter(f -> f.toString().endsWith(".zip")).sorted(Comparator.comparingLong(f -> f.toFile().lastModified())).toList();
        }
        for (Path old : zips.subList(0, Math.max(0, zips.size() - MAX_PER_OWNER))) {
            Files.deleteIfExists(old);
            Files.deleteIfExists(folder.resolve(old.getFileName().toString().replace(".zip", ".json")));
        }
    }
}
