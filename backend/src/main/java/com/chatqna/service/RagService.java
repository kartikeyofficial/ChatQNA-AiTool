package com.chatqna.service;

import com.chatqna.config.AppProperties;
import com.chatqna.dto.DocumentDtos.DocumentSummaryDto;
import com.chatqna.dto.DocumentDtos.UploadDocumentResponse;
import com.chatqna.dto.QaDtos.AskQuestionRequest;
import com.chatqna.dto.QaDtos.CitationDto;
import com.chatqna.dto.QaDtos.QaResponseDto;
import com.chatqna.entity.QaHistory;
import com.chatqna.entity.UploadedDocument;
import com.chatqna.entity.User;
import com.chatqna.repository.QaHistoryRepository;
import com.chatqna.repository.UploadedDocumentRepository;
import com.chatqna.repository.UserRepository;
import com.chatqna.service.DocumentParserService.TextChunk;
import com.chatqna.service.PineconeClientService.PineconeMatch;
import com.chatqna.service.PineconeClientService.PineconeVector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final UserRepository userRepository;
    private final UploadedDocumentRepository documentRepository;
    private final QaHistoryRepository qaHistoryRepository;
    private final DocumentParserService parserService;
    private final GeminiClientService geminiClient;
    private final PineconeClientService pineconeClient;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public RagService(UserRepository userRepository,
                      UploadedDocumentRepository documentRepository,
                      QaHistoryRepository qaHistoryRepository,
                      DocumentParserService parserService,
                      GeminiClientService geminiClient,
                      PineconeClientService pineconeClient,
                      AppProperties appProperties,
                      ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.documentRepository = documentRepository;
        this.qaHistoryRepository = qaHistoryRepository;
        this.parserService = parserService;
        this.geminiClient = geminiClient;
        this.pineconeClient = pineconeClient;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    public UploadDocumentResponse uploadAndIndex(Long userId,
                                                 MultipartFile file,
                                                 @Nullable String geminiKey,
                                                 @Nullable String pineconeKey,
                                                 @Nullable String pineconeHost) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String fullText = parserService.extractText(file);
        List<TextChunk> chunks = parserService.chunkText(fullText);

        String namespace = "user-" + userId;
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.txt";
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

        UploadedDocument doc = new UploadedDocument();
        doc.setUser(user);
        doc.setFileName(fileName);
        doc.setContentType(contentType);
        doc.setFileSize(file.getSize());
        doc.setPineconeNamespace(namespace);
        doc.setStatus(UploadedDocument.Status.PROCESSING);
        doc.setExtractedPreview(fullText.length() > 360 ? fullText.substring(0, 360) + "..." : fullText);
        doc = documentRepository.save(doc);

        try {
            List<String> chunkTexts = chunks.stream().map(TextChunk::text).toList();
            List<List<Float>> embeddings = geminiClient.embedDocuments(chunkTexts, geminiKey);

            if (embeddings.size() != chunks.size()) {
                throw new IllegalStateException("Embedding count mismatch from Gemini");
            }

            List<PineconeVector> vectors = new ArrayList<>(chunks.size());
            for (int i = 0; i < chunks.size(); i++) {
                TextChunk chunk = chunks.get(i);
                String vectorId = vectorId(doc.getId(), chunk.index());
                vectors.add(new PineconeVector(
                        vectorId,
                        embeddings.get(i),
                        Map.of(
                                "documentId", doc.getId(),
                                "fileName", fileName,
                                "chunkIndex", chunk.index(),
                                "text", chunk.text()
                        )
                ));
            }

            pineconeClient.upsertVectors(namespace, vectors, pineconeKey, pineconeHost);

            doc.setChunkCount(chunks.size());
            doc.setStatus(UploadedDocument.Status.READY);
            doc = documentRepository.save(doc);

            return new UploadDocumentResponse(
                    "Document indexed into Pinecone (" + chunks.size() + " chunks)",
                    DocumentSummaryDto.from(doc)
            );
        } catch (Exception ex) {
            doc.setStatus(UploadedDocument.Status.FAILED);
            doc.setErrorMessage(ex.getMessage());
            documentRepository.save(doc);
            if (ex instanceof IllegalStateException ise) {
                throw ise;
            }
            throw new IllegalStateException("Failed to index document: " + ex.getMessage(), ex);
        }
    }

    @Transactional(readOnly = true)
    public List<DocumentSummaryDto> listDocuments(Long userId) {
        return documentRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(DocumentSummaryDto::from)
                .toList();
    }

    @Transactional
    public void deleteDocument(Long userId,
                               Long documentId,
                               @Nullable String pineconeKey,
                               @Nullable String pineconeHost) {
        UploadedDocument doc = documentRepository.findByIdAndUserId(documentId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found"));

        if (doc.getChunkCount() > 0) {
            List<String> ids = new ArrayList<>(doc.getChunkCount());
            for (int i = 0; i < doc.getChunkCount(); i++) {
                ids.add(vectorId(doc.getId(), i));
            }
            try {
                pineconeClient.deleteVectorsByIds(doc.getPineconeNamespace(), ids, pineconeKey, pineconeHost);
            } catch (Exception ex) {
                log.warn("Could not delete Pinecone vectors for document {}: {}", documentId, ex.getMessage());
            }
        }

        qaHistoryRepository.deleteByDocumentIdAndUserId(documentId, userId);
        documentRepository.delete(doc);
    }

    @Transactional
    public QaResponseDto askQuestion(Long userId,
                                     AskQuestionRequest request,
                                     @Nullable String geminiKey,
                                     @Nullable String pineconeKey,
                                     @Nullable String pineconeHost) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        UploadedDocument doc = documentRepository.findByIdAndUserId(request.documentId(), userId)
                .orElseThrow(() -> new IllegalArgumentException("Selected document not found"));

        if (doc.getStatus() != UploadedDocument.Status.READY) {
            throw new IllegalStateException("This document is not ready for Q&A (status: " + doc.getStatus() + ")");
        }

        int topK = request.topK() != null && request.topK() > 0
                ? Math.min(request.topK(), 12)
                : appProperties.getPinecone().getTopK();

        List<Float> queryEmbedding = geminiClient.embedQuery(request.question(), geminiKey);
        List<PineconeMatch> matches = pineconeClient.queryVectors(
                doc.getPineconeNamespace(),
                queryEmbedding,
                doc.getId(),
                topK,
                pineconeKey,
                pineconeHost
        );

        List<CitationDto> citations = matches.stream()
                .map(m -> new CitationDto(m.chunkIndex(), m.score(), m.text()))
                .toList();

        String answer;
        String modelUsed = geminiClient.getChatModelName();
        if (matches.isEmpty()) {
            answer = "I could not find any matching passages inside \"" + doc.getFileName() + "\" for that question.";
        } else {
            StringBuilder contextBuilder = new StringBuilder();
            for (PineconeMatch match : matches) {
                contextBuilder.append("[Chunk ").append(match.chunkIndex() + 1).append(" | Relevance ")
                        .append(String.format("%.2f", match.score())).append("]\n")
                        .append(match.text()).append("\n\n");
            }

            String systemPrompt = """
                    You are ChatQNA, a calm, accurate, and helpful document assistant.
                    Answer the user's question strictly using the provided document excerpts.
                    - Cite supporting excerpts inline like [Chunk 1], [Chunk 2].
                    - If the provided excerpts do not contain enough information to answer, clearly say so without inventing facts.
                    - Keep your tone warm, clear, and well-structured.
                    """;

            String userPrompt = """
                    Document: %s

                    Retrieved Excerpts:
                    %s

                    User Question:
                    %s
                    """.formatted(doc.getFileName(), contextBuilder.toString(), request.question().trim());

            answer = geminiClient.generateAnswer(systemPrompt, userPrompt, geminiKey);
        }

        QaHistory history = new QaHistory();
        history.setUser(user);
        history.setDocument(doc);
        history.setQuestion(request.question().trim());
        history.setAnswer(answer);
        history.setModelUsed(modelUsed);
        try {
            history.setCitationsJson(objectMapper.writeValueAsString(citations));
        } catch (Exception e) {
            history.setCitationsJson("[]");
        }
        history = qaHistoryRepository.save(history);

        return toDto(history, citations);
    }

    @Transactional(readOnly = true)
    public List<QaResponseDto> listHistory(Long userId, @Nullable Long documentId) {
        List<QaHistory> items = documentId != null
                ? qaHistoryRepository.findByUserIdAndDocumentIdOrderByCreatedAtDesc(userId, documentId)
                : qaHistoryRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return items.stream().map(this::toDto).toList();
    }

    @Transactional
    public void deleteHistoryItem(Long userId, Long historyId) {
        QaHistory item = qaHistoryRepository.findByIdAndUserId(historyId, userId)
                .orElseThrow(() -> new IllegalArgumentException("History entry not found"));
        qaHistoryRepository.delete(item);
    }

    private QaResponseDto toDto(QaHistory item) {
        List<CitationDto> citations = List.of();
        if (item.getCitationsJson() != null && !item.getCitationsJson().isBlank()) {
            try {
                citations = objectMapper.readValue(item.getCitationsJson(), new TypeReference<>() {});
            } catch (Exception ignored) {
            }
        }
        return toDto(item, citations);
    }

    private QaResponseDto toDto(QaHistory item, List<CitationDto> citations) {
        return new QaResponseDto(
                item.getId(),
                item.getDocument().getId(),
                item.getDocument().getFileName(),
                item.getQuestion(),
                item.getAnswer(),
                citations,
                item.getModelUsed(),
                item.getCreatedAt()
        );
    }

    private String vectorId(Long docId, int chunkIndex) {
        return "doc-" + docId + "-chunk-" + chunkIndex;
    }
}
