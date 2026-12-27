package com.chatqna.dto;

import com.chatqna.entity.User;
import jakarta.validation.constraints.*;

public class AuthDtos {

    public record SendOtpRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email
    ) {}

    public record SendOtpResponse(
            String message,
            String email,
            int expiresInMinutes,
            boolean emailDelivered,
            String devOtpPreview
    ) {}

    public record VerifyOtpRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email,
            @NotBlank(message = "6-digit OTP is required")
            @Pattern(regexp = "^\\d{6}$", message = "OTP must be exactly 6 digits")
            String otp
    ) {}

    public record OAuthLoginRequest(
            String idToken,
            @Email(message = "Invalid email format")
            String email,
            String name
    ) {}

    public record CompleteProfileRequest(
            @NotBlank(message = "Name is required")
            @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
            String name,
            @NotNull(message = "Age is required")
            @Min(value = 13, message = "Age must be at least 13")
            @Max(value = 120, message = "Age must be 120 or below")
            Integer age
    ) {}

    public record UserProfileDto(
            Long id,
            String email,
            String name,
            Integer age,
            User.AuthProvider authProvider,
            boolean profileCompleted
    ) {
        public static UserProfileDto from(User user) {
            return new UserProfileDto(
                    user.getId(),
                    user.getEmail(),
                    user.getName(),
                    user.getAge(),
                    user.getAuthProvider(),
                    user.isProfileCompleted()
            );
        }
    }

    public record AuthResponse(
            String token,
            UserProfileDto user
    ) {}
}
