package fr.oreostudios.zyra.infrastructure;

import java.util.Objects;
import java.util.UUID;

public final class ObjectKey {
    private ObjectKey() {}
    public static String asset(UUID owner, UUID workspace, UUID asset) {
        return "customers/" + Objects.requireNonNull(owner) + "/workspaces/"
                + Objects.requireNonNull(workspace) + "/assets/" + Objects.requireNonNull(asset);
    }
}
