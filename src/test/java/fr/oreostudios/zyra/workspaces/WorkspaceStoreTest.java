package fr.oreostudios.zyra.workspaces;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceStoreTest {
    @TempDir Path root;

    @Test
    void persistsReferencesAcrossStoreInstances() throws Exception {
        var owner = UUID.randomUUID();
        var store = new WorkspaceStore(root);
        var workspace = store.create(owner, "Dragon pack");
        var asset = UUID.randomUUID();
        var revision = UUID.randomUUID();
        store.addAsset(owner, workspace.id(), asset);
        store.addAsset(owner, workspace.id(), asset);
        store.addRevision(owner, workspace.id(), revision);
        var restored = new WorkspaceStore(root).get(owner, workspace.id());
        assertEquals(List.of(asset), restored.assets());
        assertEquals(List.of(revision), restored.revisions());
    }

    @Test
    void rejectsAnotherCustomer() throws Exception {
        var store = new WorkspaceStore(root);
        var workspace = store.create(UUID.randomUUID(), "Private pack");
        var other = UUID.randomUUID();
        assertThrows(NoSuchFileException.class, () -> store.get(other, workspace.id()));
        assertThrows(NoSuchFileException.class,
                () -> store.addAsset(other, workspace.id(), UUID.randomUUID()));
    }
}
