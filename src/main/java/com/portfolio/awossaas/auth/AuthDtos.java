package com.portfolio.awossaas.auth;

import com.portfolio.awossaas.user.Role;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, Role role, String tenant) {
    }

    public record CurrentUserResponse(UUID id, String username, Role role, String tenant) {
    }
}
