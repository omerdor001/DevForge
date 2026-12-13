package com.devforge.account.api;

import java.util.UUID;

import com.devforge.account.application.AccountService.AccountView;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password,
            @NotBlank @Size(max = 80) String displayName) {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password) {
    }

    public record MeResponse(UUID id, String email, String displayName, boolean onboardingCompleted,
            boolean emailVerified) {

        static MeResponse from(AccountView view) {
            return new MeResponse(view.id(), view.email(), view.displayName(), view.onboardingCompleted(),
                    view.emailVerified());
        }
    }

    public record VerifyEmailRequest(@NotBlank @Size(max = 100) String token) {
    }

    public record PasswordResetRequest(@NotBlank @Size(max = 254) String email) {
    }

    public record PasswordResetConfirmRequest(
            @NotBlank @Size(max = 100) String token,
            @NotBlank @Size(max = 128) String newPassword) {
    }
}
