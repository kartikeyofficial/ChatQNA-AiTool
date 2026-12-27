package com.chatqna.controller;

import com.chatqna.config.AppProperties;
import com.chatqna.dto.HealthDtos.SystemInfoDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PublicController {

    private final AppProperties appProperties;
    private final String mailHost;
    private final String mailPassword;

    public PublicController(AppProperties appProperties,
                            @Value("${spring.mail.host:}") String mailHost,
                            @Value("${spring.mail.password:}") String mailPassword) {
        this.appProperties = appProperties;
        this.mailHost = mailHost;
        this.mailPassword = mailPassword;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "ChatQNA Backend",
                "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/public/info")
    public SystemInfoDto systemInfo() {
        boolean geminiConfigured = isPresent(appProperties.getGemini().getApiKey());
        boolean pineconeConfigured = isPresent(appProperties.getPinecone().getApiKey());
        boolean googleConfigured = isPresent(appProperties.getOauth().getGoogle().getClientId());
        boolean appleConfigured = isPresent(appProperties.getOauth().getApple().getClientId());
        boolean smtpConfigured = isPresent(mailHost) && isPresent(mailPassword);

        return new SystemInfoDto(
                "ChatQNA",
                "Serene Document Question & Answering powered by Gemini & Pinecone RAG",
                geminiConfigured,
                pineconeConfigured,
                googleConfigured,
                appleConfigured,
                smtpConfigured,
                appProperties.getOauth().isAllowDemoFallback(),
                appProperties.getOauth().getGoogle().getClientId(),
                appProperties.getOauth().getApple().getClientId(),
                appProperties.getGemini().getChatModel(),
                appProperties.getGemini().getEmbeddingModel()
        );
    }

    private boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }
}
