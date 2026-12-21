package fr.oreostudios.zyra.testing;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

public final class SandboxPlan {
    private static final Pattern IMAGE = Pattern.compile("[a-z0-9][a-z0-9./:_-]*@sha256:[a-f0-9]{64}");
    private final String trustedImage;

    public SandboxPlan(String trustedImage) {
        if (trustedImage == null || !IMAGE.matcher(trustedImage).matches())
            throw new IllegalArgumentException("Digest-pinned trusted image required");
        this.trustedImage = trustedImage;
    }

    public record Job(String containerName, List<String> arguments, int timeoutSeconds) {
        public Job { arguments = List.copyOf(arguments); }
    }

    public Job plan(UUID jobId, Path stagedPack) {
        Objects.requireNonNull(jobId);
        String path = Objects.requireNonNull(stagedPack).toAbsolutePath().normalize().toString();
        if (path.contains(",") || path.contains("\n") || path.contains("\r") || path.contains("\""))
            throw new IllegalArgumentException("Unsupported mount path");
        String name = "zyra-test-" + jobId;
        return new Job(name, List.of("docker", "run", "--rm", "--pull=never",
                "--name", name, "--network=none", "--read-only",
                "--cap-drop=ALL", "--security-opt=no-new-privileges",
                "--user=10001:10001", "--memory=2g", "--memory-swap=2g",
                "--cpus=2", "--pids-limit=256",
                "--tmpfs", "/tmp:rw,noexec,nosuid,nodev,size=128m",
                "--tmpfs", "/work:rw,nosuid,nodev,size=512m",
                "--mount", "type=bind,source=" + path + ",target=/input/pack.zip,readonly",
                trustedImage), 180);
    }
}
