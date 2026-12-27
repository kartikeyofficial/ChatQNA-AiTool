package com.chatqna.service;

import com.chatqna.config.AppProperties;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PineconeClientService {

    public record PineconeVector(String id, List<Float> values, Map<String, Object> metadata) {}
    public record PineconeMatch(String id, double score, int chunkIndex, String text) {}

    private final AppProperties appProperties;
    private final RestClient restClient;
    private final Map<String, String> resolvedHostCache = new ConcurrentHashMap<>();

    public PineconeClientService(AppProperties appProperties, RestClient.Builder restClientBuilder) {
        this.appProperties = appProperties;
        this.restClient = restClientBuilder.build();
    }

    public void upsertVectors(String namespace,
                              List<PineconeVector> vectors,
                              @Nullable String overrideApiKey,
                              @Nullable String overrideHost) {
        String apiKey = resolveApiKey(overrideApiKey);
        String host = resolveHost(apiKey, overrideHost);

        int batchSize = 100;
        for (int i = 0; i < vectors.size(); i += batchSize) {
            List<PineconeVector> batch = vectors.subList(i, Math.min(i + batchSize, vectors.size()));
            List<Map<String, Object>> payloadVectors = new ArrayList<>(batch.size());
            for (PineconeVector v : batch) {
                payloadVectors.add(Map.of(
                        "id", v.id(),
                        "values", v.values(),
                        "metadata", v.metadata()
                ));
            }

            try {
                restClient.post()
                        .uri(host + "/vectors/upsert")
                        .header("Api-Key", apiKey)
                        .header("X-Pinecone-API-Version", appProperties.getPinecone().getApiVersion())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "vectors", payloadVectors,
                                "namespace", namespace
                        ))
                        .retrieve()
                        .toBodilessEntity();
            } catch (RestClientResponseException ex) {
                throw new IllegalStateException("Pinecone upsert error (" + ex.getStatusCode().value() + "): "
                        + ex.getResponseBodyAsString());
            }
        }
    }

    public List<PineconeMatch> queryVectors(String namespace,
                                            List<Float> queryEmbedding,
                                            long documentId,
                                            int topK,
                                            @Nullable String overrideApiKey,
                                            @Nullable String overrideHost) {
        String apiKey = resolveApiKey(overrideApiKey);
        String host = resolveHost(apiKey, overrideHost);

        Map<String, Object> body = Map.of(
                "namespace", namespace,
                "vector", queryEmbedding,
                "topK", topK,
                "includeMetadata", true,
                "filter", Map.of("documentId", Map.of("$eq", documentId))
        );

        try {
            JsonNode response = restClient.post()
                    .uri(host + "/query")
                    .header("Api-Key", apiKey)
                    .header("X-Pinecone-API-Version", appProperties.getPinecone().getApiVersion())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            List<PineconeMatch> matches = new ArrayList<>();
            if (response != null && response.has("matches")) {
                for (JsonNode match : response.get("matches")) {
                    JsonNode meta = match.path("metadata");
                    matches.add(new PineconeMatch(
                            match.path("id").asString(""),
                            match.path("score").asDouble(0.0),
                            meta.path("chunkIndex").asInt(0),
                            meta.path("text").asString("")
                    ));
                }
            }
            return matches;
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("Pinecone query error (" + ex.getStatusCode().value() + "): "
                    + ex.getResponseBodyAsString());
        }
    }

    public void deleteVectorsByIds(String namespace,
                                   List<String> vectorIds,
                                   @Nullable String overrideApiKey,
                                   @Nullable String overrideHost) {
        if (vectorIds.isEmpty()) return;
        String apiKey = resolveApiKey(overrideApiKey);
        String host = resolveHost(apiKey, overrideHost);

        try {
            restClient.post()
                    .uri(host + "/vectors/delete")
                    .header("Api-Key", apiKey)
                    .header("X-Pinecone-API-Version", appProperties.getPinecone().getApiVersion())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "ids", vectorIds,
                            "namespace", namespace
                    ))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("Pinecone delete error (" + ex.getStatusCode().value() + "): "
                    + ex.getResponseBodyAsString());
        }
    }

    private String resolveApiKey(@Nullable String overrideApiKey) {
        if (overrideApiKey != null && !overrideApiKey.isBlank()) {
            return overrideApiKey.trim();
        }
        String configured = appProperties.getPinecone().getApiKey();
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        throw new IllegalStateException(
                "Pinecone API key is not configured. Set PINECONE_API_KEY in backend env or enter it in AI & Vector Settings.");
    }

    private String resolveHost(String apiKey, @Nullable String overrideHost) {
        String candidate = (overrideHost != null && !overrideHost.isBlank())
                ? overrideHost.trim()
                : appProperties.getPinecone().getIndexHost();

        if (candidate != null && !candidate.isBlank()) {
            return normalizeHost(candidate);
        }

        String indexName = appProperties.getPinecone().getIndexName();
        if (indexName == null || indexName.isBlank()) {
            throw new IllegalStateException("Pinecone index host or index name must be configured.");
        }

        return resolvedHostCache.computeIfAbsent(indexName, name -> {
            try {
                JsonNode indexInfo = restClient.get()
                        .uri("https://api.pinecone.io/indexes/{indexName}", name)
                        .header("Api-Key", apiKey)
                        .header("X-Pinecone-API-Version", appProperties.getPinecone().getApiVersion())
                        .retrieve()
                        .body(JsonNode.class);
                if (indexInfo == null || !indexInfo.hasNonNull("host")) {
                    throw new IllegalStateException("Could not resolve Pinecone host for index: " + name);
                }
                return normalizeHost(indexInfo.get("host").asString());
            } catch (RestClientResponseException ex) {
                throw new IllegalStateException("Pinecone describe index error (" + ex.getStatusCode().value() + "): "
                        + ex.getResponseBodyAsString());
            }
        });
    }

    private String normalizeHost(String host) {
        String cleaned = host.trim();
        if (cleaned.endsWith("/")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        if (!cleaned.startsWith("http://") && !cleaned.startsWith("https://")) {
            cleaned = "https://" + cleaned;
        }
        return cleaned;
    }
}
