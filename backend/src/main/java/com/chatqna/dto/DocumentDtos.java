package com.chatqna.dto;

import com.chatqna.entity.UploadedDocument;

import java.time.Instant;

public class DocumentDtos {

    public record DocumentSummaryDto(
            Long id,
            String fileName,
            String contentType,
            long fileSize,
            int chunkCount,
            UploadedDocument.Status status,
            String extractedPreview,
            String errorMessage,
            Instant createdAt
    ) {
        public static DocumentSummaryDto from(UploadedDocument doc) {
            return new DocumentSummaryDto(
                    doc.getId(),
                    doc.getFileName(),
                    doc.getContentType(),
                    doc.getFileSize(),
                    doc.getChunkCount(),
                    doc.getStatus(),
                    doc.getExtractedPreview(),
                    doc.getErrorMessage(),
                    doc.getCreatedAt()
            );
        }
    }

    public record UploadDocumentResponse(
            String message,
            DocumentSummaryDto document
    ) {}
}
