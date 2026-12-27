package com.chatqna.service;

import com.chatqna.config.AppProperties;
import com.chatqna.dto.AuthDtos.SendOtpResponse;
import com.chatqna.entity.OtpVerification;
import com.chatqna.repository.OtpVerificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

@Service
public class OtpEmailService {

    private static final Logger log = LoggerFactory.getLogger(OtpEmailService.class);
    private static final int MAX_ATTEMPTS = 5;

    private final OtpVerificationRepository otpRepository;
    private final AppProperties appProperties;
    private final JavaMailSender mailSender;
    private final String mailHost;
    private final String mailUsername;
    private final String mailPassword;
    private final SecureRandom secureRandom = new SecureRandom();

    public OtpEmailService(OtpVerificationRepository otpRepository,
                           AppProperties appProperties,
                           ObjectProvider<JavaMailSender> mailSenderProvider,
                           @Value("${spring.mail.host:}") String mailHost,
                           @Value("${spring.mail.username:}") String mailUsername,
                           @Value("${spring.mail.password:}") String mailPassword) {
        this.otpRepository = otpRepository;
        this.appProperties = appProperties;
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
        this.mailPassword = mailPassword;
    }

    @Transactional
    public SendOtpResponse generateAndSendOtp(String rawEmail) {
        String email = rawEmail.trim().toLowerCase();

        otpRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(email)
                .ifPresent(existing -> {
                    existing.setUsed(true);
                    otpRepository.save(existing);
                });

        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        int expiryMinutes = appProperties.getOtp().getExpiryMinutes();

        OtpVerification entity = new OtpVerification();
        entity.setEmail(email);
        entity.setOtpHash(hashOtp(email, otp));
        entity.setExpiresAt(Instant.now().plus(expiryMinutes, ChronoUnit.MINUTES));
        otpRepository.save(entity);

        boolean delivered = trySendEmail(email, otp, expiryMinutes);
        String devPreview = (!delivered && appProperties.getOtp().isExposeInDev()) ? otp : null;

        if (!delivered) {
            log.info("Generated 6-digit OTP for {} (sender: {}, SMTP password not configured): {}",
                    email, appProperties.getOtp().getSenderEmail(), otp);
        }

        String message = delivered
                ? "We sent a 6-digit verification code to " + email + " from " + appProperties.getOtp().getSenderEmail()
                : "6-digit verification code generated for " + email;

        return new SendOtpResponse(message, email, expiryMinutes, delivered, devPreview);
    }

    @Transactional
    public void verifyOtp(String rawEmail, String otp) {
        String email = rawEmail.trim().toLowerCase();
        OtpVerification record = otpRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(email)
                .orElseThrow(() -> new IllegalArgumentException("No active verification code found. Please request a new 6-digit code."));

        if (record.getExpiresAt().isBefore(Instant.now())) {
            record.setUsed(true);
            otpRepository.save(record);
            throw new IllegalArgumentException("Your 6-digit code has expired. Please request a new one.");
        }

        if (record.getAttemptCount() >= MAX_ATTEMPTS) {
            record.setUsed(true);
            otpRepository.save(record);
            throw new IllegalArgumentException("Too many incorrect attempts. Please request a new 6-digit code.");
        }

        String expectedHash = hashOtp(email, otp.trim());
        if (!MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                record.getOtpHash().getBytes(StandardCharsets.UTF_8))) {
            record.setAttemptCount(record.getAttemptCount() + 1);
            otpRepository.save(record);
            throw new IllegalArgumentException("Incorrect 6-digit code. Please double-check and try again.");
        }

        record.setUsed(true);
        otpRepository.save(record);
    }

    private boolean trySendEmail(String email, String otp, int expiryMinutes) {
        if (mailSender == null
                || mailHost == null || mailHost.isBlank()
                || mailUsername == null || mailUsername.isBlank()
                || mailPassword == null || mailPassword.isBlank()) {
            return false;
        }
        try {
            String fromAddress = (appProperties.getOtp().getSenderEmail() != null
                    && !appProperties.getOtp().getSenderEmail().isBlank())
                    ? appProperties.getOtp().getSenderEmail().trim()
                    : mailUsername.trim();

            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setReplyTo(fromAddress);
            message.setTo(email);
            message.setSubject("Your ChatQNA 6-Digit Verification Code");
            message.setText("""
                    Hello,

                    Your calm workspace verification code is: %s

                    This 6-digit code expires in %d minutes.
                    If you did not request this code, you can safely ignore this email.

                    Warmly,
                    ChatQNA Studio
                    """.formatted(otp, expiryMinutes));
            mailSender.send(message);
            return true;
        } catch (Exception ex) {
            log.warn("Failed to send OTP email to {}: {}", email, ex.getMessage());
            return false;
        }
    }

    private String hashOtp(String email, String otp) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((email + ":" + otp).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
