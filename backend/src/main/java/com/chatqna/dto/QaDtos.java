package com.chatqna.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class QaDtos {

    public record AskQuestionRequest(
            @NotNull(message = "Please select a document")
            Long documentId,
            @NotBlank(message = "Please enter a question")
            @Size(max = 2000, message = "Question is too long (max 2000 characters)")
            String question,
            Integer topK
    ) {}

    public record CitationDto(
            int chunkIndex,
            double score,
            String excerpt
    ) {}

    public record QaResponseDto(
            Long id,
            Long documentId,
            String documentName,
            String question,
            String answer,
            List<CitationDto> citations,
            String modelUsed,
            Instant createdAt
    ) {}
}
