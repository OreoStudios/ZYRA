package fr.oreostudios.zyra.testing;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SandboxPlanTest {
    private final String image = "zyra-test@sha256:" + "a".repeat(64);

    @Test
    void createsRestrictedContainerPlan() {
        var job = new SandboxPlan(image).plan(UUID.randomUUID(), Path.of("pack.zip"));
        assertTrue(job.arguments().contains("--network=none"));
        assertTrue(job.arguments().contains("--read-only"));
        assertTrue(job.arguments().contains("--cap-drop=ALL"));
        assertTrue(job.arguments().contains("--memory=2g"));
        assertTrue(job.arguments().contains("--pull=never"));
        assertEquals(180, job.timeoutSeconds());
        assertEquals(image, job.arguments().getLast());
    }

    @Test
    void rejectsMutableImagesAndMountInjection() {
        assertThrows(IllegalArgumentException.class, () -> new SandboxPlan("zyra-test:latest"));
        assertThrows(IllegalArgumentException.class,
                () -> new SandboxPlan(image).plan(UUID.randomUUID(), Path.of("pack,readonly=false.zip")));
    }
}
