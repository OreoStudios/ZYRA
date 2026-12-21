package fr.oreostudios.zyra.delivery;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DeliveryPlannerTest {
    private final DeliveryPlanner planner = new DeliveryPlanner();
    private final UUID owner = UUID.randomUUID(), workspace = UUID.randomUUID();
    private final byte[] pack = {1, 2, 3};
    private DeliveryPlanner.Revision revision(DeliveryPlanner.Verification status) {
        return new DeliveryPlanner.Revision(owner, workspace, UUID.randomUUID(), null,
                DeliveryPlanner.digest(pack), status);
    }
    @Test
    void requiresRuntimeEvidenceAndMatchingDigest() {
        var verified = revision(DeliveryPlanner.Verification.RUNTIME_PASSED);
        assertArrayEquals(pack, planner.prepare(owner, workspace, verified, pack).attachment());
        assertThrows(IllegalArgumentException.class,
                () -> planner.prepare(owner, workspace, verified, new byte[]{4}));
        assertThrows(IllegalStateException.class, () -> planner.prepare(owner, workspace,
                revision(DeliveryPlanner.Verification.STRUCTURAL_ONLY), pack));
        assertThrows(SecurityException.class,
                () -> planner.prepare(UUID.randomUUID(), workspace, verified, pack));
    }
    @Test
    void newRevisionPreservesParentAndRequiresFreshVerification() {
        var previous = revision(DeliveryPlanner.Verification.RUNTIME_PASSED);
        var next = planner.next(owner, workspace, previous, new byte[]{4});
        assertEquals(previous.id(), next.parent());
        assertNotEquals(previous.id(), next.id());
        assertEquals(DeliveryPlanner.Verification.STRUCTURAL_ONLY, next.verification());
    }
}
