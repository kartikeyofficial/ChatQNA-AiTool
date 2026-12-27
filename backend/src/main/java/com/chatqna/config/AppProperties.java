package com.chatqna.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Cors cors = new Cors();
    private Jwt jwt = new Jwt();
    private Otp otp = new Otp();
    private Oauth oauth = new Oauth();
    private Gemini gemini = new Gemini();
    private Pinecone pinecone = new Pinecone();
    private Rag rag = new Rag();

    public Cors getCors() { return cors; }
    public void setCors(Cors cors) { this.cors = cors; }
    public Jwt getJwt() { return jwt; }
    public void setJwt(Jwt jwt) { this.jwt = jwt; }
    public Otp getOtp() { return otp; }
    public void setOtp(Otp otp) { this.otp = otp; }
    public Oauth getOauth() { return oauth; }
    public void setOauth(Oauth oauth) { this.oauth = oauth; }
    public Gemini getGemini() { return gemini; }
    public void setGemini(Gemini gemini) { this.gemini = gemini; }
    public Pinecone getPinecone() { return pinecone; }
    public void setPinecone(Pinecone pinecone) { this.pinecone = pinecone; }
    public Rag getRag() { return rag; }
    public void setRag(Rag rag) { this.rag = rag; }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:4200");
        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
    }

    public static class Jwt {
        private String secret;
        private long expirationMs = 604800000L;
        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public long getExpirationMs() { return expirationMs; }
        public void setExpirationMs(long expirationMs) { this.expirationMs = expirationMs; }
    }

    public static class Otp {
        private String senderEmail = "rajputkartikey10@gmail.com";
        private int expiryMinutes = 10;
        private boolean exposeInDev = true;
        public String getSenderEmail() { return senderEmail; }
        public void setSenderEmail(String senderEmail) { this.senderEmail = senderEmail; }
        public int getExpiryMinutes() { return expiryMinutes; }
        public void setExpiryMinutes(int expiryMinutes) { this.expiryMinutes = expiryMinutes; }
        public boolean isExposeInDev() { return exposeInDev; }
        public void setExposeInDev(boolean exposeInDev) { this.exposeInDev = exposeInDev; }
    }

    public static class Oauth {
        private Provider google = new Provider();
        private Provider apple = new Provider();
        private boolean allowDemoFallback = true;
        public Provider getGoogle() { return google; }
        public void setGoogle(Provider google) { this.google = google; }
        public Provider getApple() { return apple; }
        public void setApple(Provider apple) { this.apple = apple; }
        public boolean isAllowDemoFallback() { return allowDemoFallback; }
        public void setAllowDemoFallback(boolean allowDemoFallback) { this.allowDemoFallback = allowDemoFallback; }

        public static class Provider {
            private String clientId = "";
            public String getClientId() { return clientId; }
            public void setClientId(String clientId) { this.clientId = clientId; }
        }
    }

    public static class Gemini {
        private String apiKey = "";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private String embeddingModel = "gemini-embedding-001";
        private String chatModel = "gemini-2.5-flash";
        private int embeddingDimension = 768;
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getEmbeddingModel() { return embeddingModel; }
        public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
        public String getChatModel() { return chatModel; }
        public void setChatModel(String chatModel) { this.chatModel = chatModel; }
        public int getEmbeddingDimension() { return embeddingDimension; }
        public void setEmbeddingDimension(int embeddingDimension) { this.embeddingDimension = embeddingDimension; }
    }

    public static class Pinecone {
        private String apiKey = "";
        private String indexHost = "";
        private String indexName = "rag-qna-index";
        private String apiVersion = "2025-04";
        private int topK = 5;
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getIndexHost() { return indexHost; }
        public void setIndexHost(String indexHost) { this.indexHost = indexHost; }
        public String getIndexName() { return indexName; }
        public void setIndexName(String indexName) { this.indexName = indexName; }
        public String getApiVersion() { return apiVersion; }
        public void setApiVersion(String apiVersion) { this.apiVersion = apiVersion; }
        public int getTopK() { return topK; }
        public void setTopK(int topK) { this.topK = topK; }
    }

    public static class Rag {
        private int chunkSize = 1000;
        private int chunkOverlap = 200;
        public int getChunkSize() { return chunkSize; }
        public void setChunkSize(int chunkSize) { this.chunkSize = chunkSize; }
        public int getChunkOverlap() { return chunkOverlap; }
        public void setChunkOverlap(int chunkOverlap) { this.chunkOverlap = chunkOverlap; }
    }
}
