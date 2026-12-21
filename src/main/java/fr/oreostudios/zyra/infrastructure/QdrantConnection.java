package fr.oreostudios.zyra.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

@Component
@Profile("infrastructure")
public class QdrantConnection {
    private final RestClient client;
    public QdrantConnection(@Value("${zyra.infrastructure.qdrant-url}") String url,
                            @Value("${zyra.infrastructure.qdrant-api-key}") String key) {
        if (key.isBlank()) throw new IllegalArgumentException("Qdrant API key required");
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(5000);
        client = RestClient.builder().baseUrl(url).defaultHeader("api-key", key)
                .requestFactory(factory).build();
    }
    public com.fasterxml.jackson.databind.JsonNode searchApproved(String version, java.util.List<Double> vector, int limit) {
        return client.post().uri("/collections/approved_knowledge/points/search")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(VectorQuery.approvedSearch(version, vector, limit))
                .retrieve().body(com.fasterxml.jackson.databind.JsonNode.class);
    }
    public boolean reachable() {
        try {
            return client.get().uri("/collections").retrieve().toBodilessEntity()
                    .getStatusCode().is2xxSuccessful();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
