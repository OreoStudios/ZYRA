package fr.oreostudios.zyra.delivery;

import java.util.*;
import java.security.*;
import java.util.HexFormat;

public final class DeliveryPlanner {
    public enum Verification { STRUCTURAL_ONLY, RUNTIME_PASSED, FAILED }
    public record Revision(UUID owner, UUID workspace, UUID id, UUID parent,
                           String sha256, Verification verification) {
        public Revision {
            Objects.requireNonNull(owner);
            Objects.requireNonNull(workspace);
            Objects.requireNonNull(id);
            Objects.requireNonNull(verification);
            if (sha256 == null || !sha256.matches("[a-f0-9]{64}") || id.equals(parent))
                throw new IllegalArgumentException("Invalid revision");
        }
    }
    public record Delivery(String filename, String message, byte[] attachment) {
        public Delivery { attachment = attachment.clone(); }
        @Override public byte[] attachment() { return attachment.clone(); }
    }
    public Delivery prepare(UUID owner, UUID workspace, Revision revision, byte[] pack) {
        authorize(owner, workspace, revision);
        if (revision.verification() != Verification.RUNTIME_PASSED)
            throw new IllegalStateException("Runtime verification required");
        if (pack.length == 0 || pack.length > 8 * 1024 * 1024)
            throw new IllegalArgumentException("Attachment size limit");
        byte[] snapshot = pack.clone();
        if (!digest(snapshot).equals(revision.sha256()))
            throw new IllegalArgumentException("Artifact digest mismatch");
        return new Delivery("zyra-" + revision.id() + ".zip",
                "Your pack revision passed the configured runtime checks. "
                + "Keep this revision for future modifications.", snapshot);
    }
    public Revision next(UUID owner, UUID workspace, Revision previous, byte[] pack) {
        authorize(owner, workspace, previous);
        if (pack.length == 0 || pack.length > 8 * 1024 * 1024)
            throw new IllegalArgumentException("Artifact size limit");
        return new Revision(owner, workspace, UUID.randomUUID(), previous.id(),
                digest(pack), Verification.STRUCTURAL_ONLY);
    }
    private void authorize(UUID owner, UUID workspace, Revision revision) {
        if (!revision.owner().equals(owner) || !revision.workspace().equals(workspace))
            throw new SecurityException("Revision unavailable");
    }
    public static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
