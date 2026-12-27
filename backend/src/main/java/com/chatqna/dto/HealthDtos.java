package com.chatqna.dto;

public class HealthDtos {

    public record SystemInfoDto(
            String appName,
            String description,
            boolean geminiConfigured,
            boolean pineconeConfigured,
            boolean googleOAuthConfigured,
            boolean appleOAuthConfigured,
            boolean smtpConfigured,
            boolean demoOAuthEnabled,
            String googleClientId,
            String appleClientId,
            String chatModel,
            String embeddingModel
    ) {}
}
