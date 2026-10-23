package com.devnest.recipe.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Auth API DTO (상세 설계 2단계 5쪽). 비밀번호 길이·복잡도 정책은 DTO가 아니라 AuthService에서 검증한다. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record SignupRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank String password,
            @NotBlank @Size(max = 100) String displayName) {
    }

    public record SignupResponse(
            Long id,
            String email,
            String displayName,
            LocalDateTime createdAt) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {
    }

    /** 토큰 쌍. 리프레시 원문은 이 응답으로만 전달되고 서버에는 해시만 저장된다. */
    public record TokenResponse(
            String accessToken,
            String refreshToken,
            long expiresInSec) {
    }

    public record RefreshRequest(
            @NotBlank String refreshToken) {
    }

    public record LogoutRequest(
            @NotBlank String refreshToken) {
    }

    public record PasswordResetRequest(
            @NotBlank @Email String email) {
    }

    public record PasswordResetConfirmRequest(
            @NotBlank String token,
            @NotBlank String newPassword) {
    }
}
