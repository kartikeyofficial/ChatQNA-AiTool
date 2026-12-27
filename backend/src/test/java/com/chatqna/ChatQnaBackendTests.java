package com.chatqna;

import com.chatqna.config.AppProperties;
import com.chatqna.controller.AuthController;
import com.chatqna.controller.GlobalExceptionHandler;
import com.chatqna.controller.PublicController;
import com.chatqna.dto.AuthDtos.*;
import com.chatqna.dto.DocumentDtos.UploadDocumentResponse;
import com.chatqna.dto.QaDtos.AskQuestionRequest;
import com.chatqna.dto.QaDtos.QaResponseDto;
import com.chatqna.entity.OtpVerification;
import com.chatqna.entity.QaHistory;
import com.chatqna.entity.UploadedDocument;
import com.chatqna.entity.User;
import com.chatqna.repository.OtpVerificationRepository;
import com.chatqna.repository.QaHistoryRepository;
import com.chatqna.repository.UploadedDocumentRepository;
import com.chatqna.repository.UserRepository;
import com.chatqna.security.JwtService;
import com.chatqna.service.*;
import com.chatqna.service.PineconeClientService.PineconeMatch;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatQnaBackendTests {

    private AppProperties defaultProperties() {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("chatqna-test-secret-key-with-sufficient-entropy-2026");
        props.getOtp().setSenderEmail("rajputkartikey10@gmail.com");
        props.getOtp().setExposeInDev(true);
        props.getOauth().setAllowDemoFallback(true);
        return props;
    }

    @Test
    void otpServiceSendsFromConfiguredGmailAndVerifiesCode() {
        AppProperties props = defaultProperties();
        OtpVerificationRepository otpRepo = mock(OtpVerificationRepository.class);
        AtomicReference<OtpVerification> stored = new AtomicReference<>();

        when(otpRepo.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("ananya@example.com"))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(otpRepo.save(any(OtpVerification.class))).thenAnswer(inv -> {
            OtpVerification entity = inv.getArgument(0);
            stored.set(entity);
            return entity;
        });

        JavaMailSender mailSender = mock(JavaMailSender.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mailSender);

        OtpEmailService service = new OtpEmailService(
                otpRepo,
                props,
                provider,
                "smtp.gmail.com",
                "rajputkartikey10@gmail.com",
                "sample-app-password"
        );

        SendOtpResponse response = service.generateAndSendOtp("ananya@example.com");

        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(mailCaptor.capture());

        SimpleMailMessage sentMail = mailCaptor.getValue();
        assertThat(sentMail.getFrom()).isEqualTo("rajputkartikey10@gmail.com");
        assertThat(sentMail.getTo()).containsExactly("ananya@example.com");
        assertThat(response.emailDelivered()).isTrue();
        assertThat(response.devOtpPreview()).isNull();

        // Extract 6-digit OTP from email text and verify it succeeds
        String body = sentMail.getText();
        assertThat(body).isNotNull();
        String code = body.replaceAll("(?s).*?(\\d{6}).*", "$1");
        service.verifyOtp("ananya@example.com", code);
        assertThat(stored.get().isUsed()).isTrue();
    }

    @Test
    void fullAuthOnboardingAndRagServiceFlowWithoutH2() {
        AppProperties props = defaultProperties();
        UserRepository userRepo = mock(UserRepository.class);
        OtpVerificationRepository otpRepo = mock(OtpVerificationRepository.class);
        UploadedDocumentRepository docRepo = mock(UploadedDocumentRepository.class);
        QaHistoryRepository historyRepo = mock(QaHistoryRepository.class);

        AtomicReference<OtpVerification> otpRef = new AtomicReference<>();
        when(otpRepo.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(otpRef.get()));
        when(otpRepo.save(any(OtpVerification.class))).thenAnswer(inv -> {
            OtpVerification o = inv.getArgument(0);
            otpRef.set(o);
            return o;
        });

        AtomicReference<User> userRef = new AtomicReference<>();
        when(userRepo.findByEmailIgnoreCase("ananya@example.com"))
                .thenAnswer(inv -> Optional.ofNullable(userRef.get()));
        when(userRepo.findById(1L)).thenAnswer(inv -> Optional.ofNullable(userRef.get()));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(1L);
            userRef.set(u);
            return u;
        });

        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> emptyMailProvider = mock(ObjectProvider.class);
        when(emptyMailProvider.getIfAvailable()).thenReturn(null);

        OtpEmailService otpService = new OtpEmailService(
                otpRepo, props, emptyMailProvider, "smtp.gmail.com", "rajputkartikey10@gmail.com", "");
        OAuthTokenVerifierService oauthVerifier = new OAuthTokenVerifierService(props, RestClient.builder());
        JwtService jwtService = new JwtService(props);
        AuthService authService = new AuthService(userRepo, otpService, oauthVerifier, jwtService);

        // 1. Send 6-digit OTP (dev preview when SMTP password is blank) & verify
        SendOtpResponse otpRes = authService.sendOtp(new SendOtpRequest("ananya@example.com"));
        assertThat(otpRes.devOtpPreview()).matches("^\\d{6}$");

        AuthResponse authRes = authService.verifyOtp(new VerifyOtpRequest("ananya@example.com", otpRes.devOtpPreview()));
        assertThat(authRes.token()).isNotBlank();
        assertThat(authRes.user().profileCompleted()).isFalse();

        // 2. Complete profile (Name & Age)
        UserProfileDto profile = authService.completeProfile(1L, new CompleteProfileRequest("Ananya Sharma", 24));
        assertThat(profile.name()).isEqualTo("Ananya Sharma");
        assertThat(profile.age()).isEqualTo(24);
        assertThat(profile.profileCompleted()).isTrue();

        // 3. Upload document & ask question via RagService
        GeminiClientService geminiClient = mock(GeminiClientService.class);
        PineconeClientService pineconeClient = mock(PineconeClientService.class);
        DocumentParserService parserService = new DocumentParserService(props);
        RagService ragService = new RagService(
                userRepo, docRepo, historyRepo, parserService, geminiClient, pineconeClient, props, new ObjectMapper());

        AtomicReference<UploadedDocument> docRef = new AtomicReference<>();
        when(docRepo.save(any(UploadedDocument.class))).thenAnswer(inv -> {
            UploadedDocument d = inv.getArgument(0);
            if (d.getId() == null) d.setId(10L);
            docRef.set(d);
            return d;
        });
        when(docRepo.findByIdAndUserId(10L, 1L)).thenAnswer(inv -> Optional.ofNullable(docRef.get()));
        when(geminiClient.embedDocuments(anyList(), any())).thenReturn(List.of(List.of(0.1f, 0.2f, 0.3f)));
        doNothing().when(pineconeClient).upsertVectors(anyString(), anyList(), any(), any());

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "calm-notes.txt",
                "text/plain",
                "ChatQNA uses Gemini embeddings and Pinecone vector search.".getBytes(StandardCharsets.UTF_8)
        );
        UploadDocumentResponse uploadRes = ragService.uploadAndIndex(1L, file, null, null, null);
        assertThat(uploadRes.document().status()).isEqualTo(UploadedDocument.Status.READY);

        when(geminiClient.embedQuery(anyString(), any())).thenReturn(List.of(0.1f, 0.2f, 0.3f));
        when(pineconeClient.queryVectors(anyString(), anyList(), eq(10L), anyInt(), any(), any()))
                .thenReturn(List.of(new PineconeMatch("doc-10-chunk-0", 0.95, 0,
                        "ChatQNA uses Gemini embeddings and Pinecone vector search.")));
        when(geminiClient.getChatModelName()).thenReturn("gemini-2.5-flash");
        when(geminiClient.generateAnswer(anyString(), anyString(), any()))
                .thenReturn("ChatQNA uses Gemini embeddings and Pinecone vector search [Chunk 1].");
        when(historyRepo.save(any(QaHistory.class))).thenAnswer(inv -> {
            QaHistory h = inv.getArgument(0);
            h.setId(100L);
            return h;
        });

        QaResponseDto qa = ragService.askQuestion(
                1L, new AskQuestionRequest(10L, "What does ChatQNA use?", 5), null, null, null);
        assertThat(qa.answer()).contains("Gemini embeddings");
        assertThat(qa.citations()).hasSize(1);
    }

    @Test
    void publicAndAuthControllersRespondCorrectly() throws Exception {
        AppProperties props = defaultProperties();
        AuthService authService = mock(AuthService.class);
        when(authService.loginWithGoogle(any())).thenReturn(new AuthResponse(
                "jwt-token",
                new UserProfileDto(1L, "maya@gmail.com", "Maya", null, User.AuthProvider.GOOGLE, false)
        ));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                        new PublicController(props, "smtp.gmail.com", ""),
                        new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mockMvc.perform(get("/api/public/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appName").value("ChatQNA"))
                .andExpect(jsonPath("$.smtpConfigured").value(false));

        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken":"demo:google","email":"maya@gmail.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.authProvider").value("GOOGLE"));
    }
}
