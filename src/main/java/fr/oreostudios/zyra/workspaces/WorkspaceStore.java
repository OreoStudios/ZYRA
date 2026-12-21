package fr.oreostudios.zyra.workspaces;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public final class WorkspaceStore {
    private final Path root;
    private final ObjectMapper mapper = new ObjectMapper();
    public record Workspace(UUID owner, UUID id, String name, List<UUID> assets, List<UUID> revisions) {
        public Workspace {
            assets = List.copyOf(assets);
            revisions = List.copyOf(revisions);
        }
    }

    public WorkspaceStore(Path root) throws IOException {
        this.root = Files.createDirectories(root).toRealPath();
    }

    public synchronized Workspace create(UUID owner, String name) throws IOException {
        Objects.requireNonNull(owner);
        if (name == null || name.isBlank() || name.length() > 120)
            throw new IllegalArgumentException("Invalid workspace name");
        var workspace = new Workspace(owner, UUID.randomUUID(), name, List.of(), List.of());
        Files.createDirectory(root.resolve(workspace.id().toString()));
        save(workspace);
        return workspace;
    }

    public synchronized Workspace get(UUID owner, UUID id) throws IOException {
        Objects.requireNonNull(owner);
        var path = metadata(id);
        var workspace = mapper.readValue(path.toFile(), Workspace.class);
        if (!owner.equals(workspace.owner()) || !id.equals(workspace.id()))
            throw new NoSuchFileException("Workspace unavailable");
        return workspace;
    }

    public synchronized Workspace addAsset(UUID owner, UUID id, UUID asset) throws IOException {
        var current = get(owner, id);
        var updated = new Workspace(owner, id, current.name(), append(current.assets(), asset), current.revisions());
        save(updated);
        return updated;
    }

    public synchronized Workspace addRevision(UUID owner, UUID id, UUID revision) throws IOException {
        var current = get(owner, id);
        var updated = new Workspace(owner, id, current.name(), current.assets(), append(current.revisions(), revision));
        save(updated);
        return updated;
    }

    private List<UUID> append(List<UUID> existing, UUID value) {
        Objects.requireNonNull(value);
        if (existing.contains(value)) return existing;
        if (existing.size() >= 1000) throw new IllegalStateException("Workspace limit exceeded");
        var result = new ArrayList<>(existing);
        result.add(value);
        return result;
    }

    private Path metadata(UUID id) {
        return root.resolve(Objects.requireNonNull(id).toString()).resolve("workspace.json");
    }

    private void save(Workspace workspace) throws IOException {
        Path destination = metadata(workspace.id());
        Path temporary = Files.createTempFile(destination.getParent(), "workspace-", ".tmp");
        try {
            mapper.writeValue(temporary.toFile(), workspace);
            Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
