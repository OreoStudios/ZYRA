package fr.oreostudios.zyra.infrastructure;

import java.util.*;

public final class VectorQuery {
    private VectorQuery() {}
    public static Map<String,Object> approvedSearch(String version, List<Double> vector, int limit) {
        if (version == null || version.isBlank() || version.length() > 128 ||
                vector == null || vector.isEmpty() || vector.size() > 4096 ||
                vector.stream().anyMatch(v -> v == null || !Double.isFinite(v)) ||
                limit < 1 || limit > 20) throw new IllegalArgumentException("Invalid query");
        return Map.of("vector", List.copyOf(vector), "limit", limit,
                "with_payload", List.of("reference", "version", "text"),
                "filter", Map.of("must", List.of(
                        Map.of("key","version","match",Map.of("value",version)),
                        Map.of("key","classification","match",Map.of("value","PUBLIC_APPROVED")))));
    }
}
