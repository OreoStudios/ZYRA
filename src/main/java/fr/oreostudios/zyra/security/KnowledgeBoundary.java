package fr.oreostudios.zyra.security;

import java.util.*;

public final class KnowledgeBoundary {
    public enum Classification { PUBLIC_APPROVED, CUSTOMER_PRIVATE, INTERNAL_SOURCE, SECRET }
    public record Document(UUID owner, Classification classification, String reference, String text) {
        public Document {
            Objects.requireNonNull(classification);
            Objects.requireNonNull(reference);
            Objects.requireNonNull(text);
            if (classification == Classification.CUSTOMER_PRIVATE && owner == null)
                throw new IllegalArgumentException("Owner required");
        }
    }
    public record Context(String reference, String untrustedData) {}
    public List<Context> select(UUID authenticatedCustomer, Collection<Document> documents) {
        Objects.requireNonNull(authenticatedCustomer);
        List<Context> result = new ArrayList<>();
        int remaining = 32000;
        for (Document document : documents) {
            if (document.classification() != Classification.PUBLIC_APPROVED &&
                !(document.classification() == Classification.CUSTOMER_PRIVATE &&
                  authenticatedCustomer.equals(document.owner()))) continue;
            if (document.reference().length() > 256 || document.text().length() > 8000)
                continue;
            int size = document.reference().length() + document.text().length();
            if (size > remaining || result.size() >= 16) break;
            remaining -= size;
            result.add(new Context(document.reference(), document.text()));
        }
        return List.copyOf(result);
    }
}
