package com.chatqna.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "uploaded_documents", indexes = {
        @Index(name = "idx_docs_user_id", columnList = "user_id")
})
public class UploadedDocument {

    public enum Status {
        PROCESSING,
        READY,
        FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 120)
    private String contentType;

    @Column(nullable = false)
    private long fileSize;

    @Column(nullable = false)
    private int chunkCount = 0;

    @Column(nullable = false, length = 120)
    private String pineconeNamespace;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PROCESSING;

    @Column(columnDefinition = "TEXT")
    private String extractedPreview;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }
    public int getChunkCount() { return chunkCount; }
    public void setChunkCount(int chunkCount) { this.chunkCount = chunkCount; }
    public String getPineconeNamespace() { return pineconeNamespace; }
    public void setPineconeNamespace(String pineconeNamespace) { this.pineconeNamespace = pineconeNamespace; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getExtractedPreview() { return extractedPreview; }
    public void setExtractedPreview(String extractedPreview) { this.extractedPreview = extractedPreview; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
}
