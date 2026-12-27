package com.chatqna.service;

import com.chatqna.config.AppProperties;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GeminiClientService {

    private final AppProperties appProperties;
    private final RestClient restClient;

    public GeminiClientService(AppProperties appProperties, RestClient.Builder restClientBuilder) {
        this.appProperties = appProperties;
        this.restClient = restClientBuilder.build();
    }

    public List<List<Float>> embedDocuments(List<String> texts, @Nullable String overrideApiKey) {
        String apiKey = resolveApiKey(overrideApiKey);
        String model = appProperties.getGemini().getEmbeddingModel();
        int dimension = appProperties.getGemini().getEmbeddingDimension();
        String baseUrl = appProperties.getGemini().getBaseUrl();

        List<List<Float>> allEmbeddings = new ArrayList<>(texts.size());
        int batchSize = 50;

        for (int i = 0; i < texts.size(); i += batchSize) {
            List<String> batch = texts.subList(i, Math.min(i + batchSize, texts.size()));
            List<Map<String, Object>> requests = new ArrayList<>(batch.size());
            for (String text : batch) {
                Map<String, Object> req = new HashMap<>();
                req.put("model", "models/" + model);
                req.put("content", Map.of("parts", List.of(Map.of("text", text))));
                req.put("taskType", "RETRIEVAL_DOCUMENT");
                if (dimension > 0) {
                    req.put("outputDimensionality", dimension);
                }
                requests.add(req);
            }

            try {
                JsonNode response = restClient.post()
                        .uri(baseUrl + "/models/{model}:batchEmbedContents?key={key}", model, apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("requests", requests))
                        .retrieve()
                        .body(JsonNode.class);

                if (response == null || !response.has("embeddings")) {
                    throw new IllegalStateException("Gemini returned an empty embedding response");
                }

                for (JsonNode embNode : response.get("embeddings")) {
                    allEmbeddings.add(readFloatList(embNode.get("values")));
                }
            } catch (RestClientResponseException ex) {
                throw new IllegalStateException("Gemini embedding error (" + ex.getStatusCode().value() + "): "
                        + extractErrorMessage(ex.getResponseBodyAsString(), ex.getMessage()));
            }
        }
        return allEmbeddings;
    }

    public List<Float> embedQuery(String query, @Nullable String overrideApiKey) {
        String apiKey = resolveApiKey(overrideApiKey);
        String model = appProperties.getGemini().getEmbeddingModel();
        int dimension = appProperties.getGemini().getEmbeddingDimension();
        String baseUrl = appProperties.getGemini().getBaseUrl();

        Map<String, Object> body = new HashMap<>();
        body.put("model", "models/" + model);
        body.put("content", Map.of("parts", List.of(Map.of("text", query))));
        body.put("taskType", "RETRIEVAL_QUERY");
        if (dimension > 0) {
            body.put("outputDimensionality", dimension);
        }

        try {
            JsonNode response = restClient.post()
                    .uri(baseUrl + "/models/{model}:embedContent?key={key}", model, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.has("embedding") || !response.get("embedding").has("values")) {
                throw new IllegalStateException("Gemini query embedding failed");
            }
            return readFloatList(response.get("embedding").get("values"));
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("Gemini query embedding error (" + ex.getStatusCode().value() + "): "
                    + extractErrorMessage(ex.getResponseBodyAsString(), ex.getMessage()));
        }
    }

    public String generateAnswer(String systemInstruction, String userPrompt, @Nullable String overrideApiKey) {
        String apiKey = resolveApiKey(overrideApiKey);
        String model = appProperties.getGemini().getChatModel();
        String baseUrl = appProperties.getGemini().getBaseUrl();

        Map<String, Object> payload = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", userPrompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.25,
                        "maxOutputTokens", 1800
                )
        );

        try {
            JsonNode response = restClient.post()
                    .uri(baseUrl + "/models/{model}:generateContent?key={key}", model, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.has("candidates") || response.get("candidates").isEmpty()) {
                throw new IllegalStateException("Gemini did not return an answer candidate");
            }

            JsonNode parts = response.get("candidates").get(0).path("content").path("parts");
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : parts) {
                if (part.hasNonNull("text")) {
                    sb.append(part.get("text").asString());
                }
            }
            String answer = sb.toString().trim();
            if (answer.isEmpty()) {
                throw new IllegalStateException("Gemini returned an empty answer");
            }
            return answer;
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("Gemini generation error (" + ex.getStatusCode().value() + "): "
                    + extractErrorMessage(ex.getResponseBodyAsString(), ex.getMessage()));
        }
    }

    public String getChatModelName() {
        return appProperties.getGemini().getChatModel();
    }

    private String resolveApiKey(@Nullable String overrideApiKey) {
        if (overrideApiKey != null && !overrideApiKey.isBlank()) {
            return overrideApiKey.trim();
        }
        String configured = appProperties.getGemini().getApiKey();
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        throw new IllegalStateException(
                "Gemini API key is not configured. Set GEMINI_API_KEY in backend env or enter it in AI & Vector Settings.");
    }

    private List<Float> readFloatList(JsonNode valuesNode) {
        List<Float> list = new ArrayList<>(valuesNode.size());
        for (JsonNode v : valuesNode) {
            list.add((float) v.asDouble());
        }
        return list;
    }

    private String extractErrorMessage(String body, String fallback) {
        if (body == null || body.isBlank()) return fallback;
        int idx = body.indexOf("\"message\"");
        if (idx >= 0) {
            int colon = body.indexOf(':', idx);
            int firstQuote = body.indexOf('"', colon + 1);
            int endQuote = body.indexOf('"', firstQuote + 1);
            if (firstQuote >= 0 && endQuote > firstQuote) {
                return body.substring(firstQuote + 1, endQuote);
            }
        }
        return fallback;
    }
}
