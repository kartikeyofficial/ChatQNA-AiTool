package com.chatqna.service;

import com.chatqna.dto.AuthDtos.*;
import com.chatqna.entity.User;
import com.chatqna.repository.UserRepository;
import com.chatqna.security.JwtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OtpEmailService otpEmailService;
    private final OAuthTokenVerifierService oAuthVerifier;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       OtpEmailService otpEmailService,
                       OAuthTokenVerifierService oAuthVerifier,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.otpEmailService = otpEmailService;
        this.oAuthVerifier = oAuthVerifier;
        this.jwtService = jwtService;
    }

    public SendOtpResponse sendOtp(SendOtpRequest request) {
        return otpEmailService.generateAndSendOtp(request.email());
    }

    @Transactional
    public AuthResponse verifyOtp(VerifyOtpRequest request) {
        otpEmailService.verifyOtp(request.email(), request.otp());
        String email = request.email().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseGet(() -> {
                    User created = new User();
                    created.setEmail(email);
                    created.setAuthProvider(User.AuthProvider.EMAIL_OTP);
                    created.setProfileCompleted(false);
                    return userRepository.save(created);
                });

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, UserProfileDto.from(user));
    }

    @Transactional
    public AuthResponse loginWithGoogle(OAuthLoginRequest request) {
        OAuthTokenVerifierService.VerifiedOAuthUser verified = oAuthVerifier.verifyGoogle(request);
        return upsertOAuthUser(verified, User.AuthProvider.GOOGLE);
    }

    @Transactional
    public AuthResponse loginWithApple(OAuthLoginRequest request) {
        OAuthTokenVerifierService.VerifiedOAuthUser verified = oAuthVerifier.verifyApple(request);
        return upsertOAuthUser(verified, User.AuthProvider.APPLE);
    }

    private AuthResponse upsertOAuthUser(OAuthTokenVerifierService.VerifiedOAuthUser verified, User.AuthProvider provider) {
        User user = userRepository.findByEmailIgnoreCase(verified.email())
                .orElseGet(() -> {
                    User created = new User();
                    created.setEmail(verified.email());
                    created.setAuthProvider(provider);
                    created.setProviderSubject(verified.subject());
                    if (verified.name() != null && !verified.name().isBlank()) {
                        created.setName(verified.name());
                    }
                    created.setProfileCompleted(false);
                    return userRepository.save(created);
                });

        if (user.getProviderSubject() == null && verified.subject() != null) {
            user.setProviderSubject(verified.subject());
            user = userRepository.save(user);
        }

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, UserProfileDto.from(user));
    }

    @Transactional
    public UserProfileDto completeProfile(Long userId, CompleteProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User account not found"));

        user.setName(request.name().trim());
        user.setAge(request.age());
        user.setProfileCompleted(true);
        User saved = userRepository.save(user);
        return UserProfileDto.from(saved);
    }

    @Transactional(readOnly = true)
    public UserProfileDto getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User account not found"));
        return UserProfileDto.from(user);
    }
}
