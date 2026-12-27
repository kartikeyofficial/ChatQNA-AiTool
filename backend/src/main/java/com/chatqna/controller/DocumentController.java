package com.chatqna.controller;

import com.chatqna.dto.DocumentDtos.DocumentSummaryDto;
import com.chatqna.dto.DocumentDtos.UploadDocumentResponse;
import com.chatqna.security.AuthenticatedUser;
import com.chatqna.service.RagService;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final RagService ragService;

    public DocumentController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadDocumentResponse upload(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam("file") MultipartFile file,
            @RequestHeader(value = "X-Gemini-Api-Key", required = false) String geminiApiKey,
            @RequestHeader(value = "X-Pinecone-Api-Key", required = false) String pineconeApiKey,
            @RequestHeader(value = "X-Pinecone-Index-Host", required = false) String pineconeIndexHost) {
        return ragService.uploadAndIndex(user.userId(), file, geminiApiKey, pineconeApiKey, pineconeIndexHost);
    }

    @GetMapping
    public List<DocumentSummaryDto> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ragService.listDocuments(user.userId());
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long id,
            @RequestHeader(value = "X-Pinecone-Api-Key", required = false) String pineconeApiKey,
            @RequestHeader(value = "X-Pinecone-Index-Host", required = false) String pineconeIndexHost) {
        ragService.deleteDocument(user.userId(), id, pineconeApiKey, pineconeIndexHost);
        return Map.of("message", "Document deleted");
    }
}
