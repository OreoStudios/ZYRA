package fr.oreostudios.zyra.infrastructure;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StorageOperationsTest {
    @Test void objectKeysSeparateOwners() {
        UUID workspace = UUID.randomUUID(), asset = UUID.randomUUID();
        assertNotEquals(ObjectKey.asset(UUID.randomUUID(),workspace,asset),
                ObjectKey.asset(UUID.randomUUID(),workspace,asset));
    }
    @Test void searchRequiresApprovedVersionAndFiniteVector() {
        var query = VectorQuery.approvedSearch("v1", List.of(0.1,0.2), 5);
        assertEquals(5,query.get("limit"));
        assertEquals(Map.of("must",List.of(
                Map.of("key","version","match",Map.of("value","v1")),
                Map.of("key","classification","match",Map.of("value","PUBLIC_APPROVED")))),query.get("filter"));
        assertThrows(IllegalArgumentException.class, () -> VectorQuery.approvedSearch("v1",List.of(Double.NaN),5));
    }
}
