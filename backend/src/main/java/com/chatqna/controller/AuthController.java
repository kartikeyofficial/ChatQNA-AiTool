package com.chatqna.controller;

import com.chatqna.dto.AuthDtos.*;
import com.chatqna.security.AuthenticatedUser;
import com.chatqna.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/otp/send")
    public SendOtpResponse sendOtp(@Valid @RequestBody SendOtpRequest request) {
        return authService.sendOtp(request);
    }

    @PostMapping("/otp/verify")
    public AuthResponse verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyOtp(request);
    }

    @PostMapping("/google")
    public AuthResponse googleLogin(@RequestBody OAuthLoginRequest request) {
        return authService.loginWithGoogle(request);
    }

    @PostMapping("/apple")
    public AuthResponse appleLogin(@RequestBody OAuthLoginRequest request) {
        return authService.loginWithApple(request);
    }

    @GetMapping("/me")
    public UserProfileDto currentUser(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.getCurrentUser(user.userId());
    }

    @PutMapping("/profile")
    public UserProfileDto updateProfile(@AuthenticationPrincipal AuthenticatedUser user,
                                        @Valid @RequestBody CompleteProfileRequest request) {
        return authService.completeProfile(user.userId(), request);
    }
}
