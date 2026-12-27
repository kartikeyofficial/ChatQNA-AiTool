package com.chatqna.controller;

import com.chatqna.dto.QaDtos.AskQuestionRequest;
import com.chatqna.dto.QaDtos.QaResponseDto;
import com.chatqna.security.AuthenticatedUser;
import com.chatqna.service.RagService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/qa")
public class QaController {

    private final RagService ragService;

    public QaController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping("/ask")
    public QaResponseDto ask(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AskQuestionRequest request,
            @RequestHeader(value = "X-Gemini-Api-Key", required = false) String geminiApiKey,
            @RequestHeader(value = "X-Pinecone-Api-Key", required = false) String pineconeApiKey,
            @RequestHeader(value = "X-Pinecone-Index-Host", required = false) String pineconeIndexHost) {
        return ragService.askQuestion(user.userId(), request, geminiApiKey, pineconeApiKey, pineconeIndexHost);
    }

    @GetMapping("/history")
    public List<QaResponseDto> history(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) Long documentId) {
        return ragService.listHistory(user.userId(), documentId);
    }

    @DeleteMapping("/history/{id}")
    public Map<String, String> deleteHistory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long id) {
        ragService.deleteHistoryItem(user.userId(), id);
        return Map.of("message", "History entry removed");
    }
}
