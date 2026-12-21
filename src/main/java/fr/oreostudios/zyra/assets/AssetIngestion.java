package fr.oreostudios.zyra.assets;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

public final class AssetIngestion {
    private static final Set<String> EXTENSIONS = Set.of(
            "bbmodel", "png", "ogg", "json", "yml", "yaml", "mcmeta", "zip");
    private static final long MAX_BYTES = 25L * 1024 * 1024;
    private final Path quarantine;

    public AssetIngestion(Path quarantine) throws IOException {
        this.quarantine = Files.createDirectories(quarantine).toRealPath();
    }

    public record Receipt(UUID id, String extension, long size, String sha256) {}

    public Receipt ingest(String filename, InputStream input) throws IOException {
        Objects.requireNonNull(input);
        if (filename == null || filename.length() > 255 || filename.contains("/")
                || filename.contains("\\") || filename.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid filename");
        int dot = filename.lastIndexOf('.');
        String extension = dot > 0 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (!EXTENSIONS.contains(extension)) throw new IllegalArgumentException("Unsupported asset");
        UUID id = UUID.randomUUID();
        Path destination = quarantine.resolve(id.toString());
        MessageDigest digest = sha256();
        long size = 0;
        boolean complete = false;
        try {
            try (OutputStream output = Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    size += count;
                    if (size > MAX_BYTES) throw new IOException("Asset exceeds size limit");
                    digest.update(buffer, 0, count);
                    output.write(buffer, 0, count);
                }
                if (size == 0) throw new IOException("Empty asset");
            }
            complete = true;
            return new Receipt(id, extension, size, HexFormat.of().formatHex(digest.digest()));
        } finally {
            if (!complete) Files.deleteIfExists(destination);
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
