package fr.oreostudios.zyra.security;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeBoundaryTest {
    @Test
    void excludesSourceSecretsAndOtherCustomers() {
        var owner = UUID.randomUUID();
        var boundary = new KnowledgeBoundary();
        var docs = List.of(
            new KnowledgeBoundary.Document(null, KnowledgeBoundary.Classification.PUBLIC_APPROVED,"docs","public"),
            new KnowledgeBoundary.Document(owner, KnowledgeBoundary.Classification.CUSTOMER_PRIVATE,"asset","mine"),
            new KnowledgeBoundary.Document(UUID.randomUUID(), KnowledgeBoundary.Classification.CUSTOMER_PRIVATE,"other","foreign"),
            new KnowledgeBoundary.Document(null, KnowledgeBoundary.Classification.INTERNAL_SOURCE,"java","source"),
            new KnowledgeBoundary.Document(null, KnowledgeBoundary.Classification.SECRET,"token","secret"));
        assertEquals(List.of("public","mine"), boundary.select(owner,docs).stream()
                .map(KnowledgeBoundary.Context::untrustedData).toList());
    }

    @Test
    void boundsContextAndRequiresIdentity() {
        var boundary = new KnowledgeBoundary();
        var doc = new KnowledgeBoundary.Document(null, KnowledgeBoundary.Classification.PUBLIC_APPROVED,"docs","x".repeat(8000));
        assertTrue(boundary.select(UUID.randomUUID(), Collections.nCopies(100,doc)).size() <= 4);
        assertThrows(NullPointerException.class, () -> boundary.select(null,List.of(doc)));
    }
}
