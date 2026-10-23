package com.devnest.recipe.auth;

import com.devnest.recipe.auth.AuthDtos.LoginRequest;
import com.devnest.recipe.auth.AuthDtos.LogoutRequest;
import com.devnest.recipe.auth.AuthDtos.PasswordResetConfirmRequest;
import com.devnest.recipe.auth.AuthDtos.PasswordResetRequest;
import com.devnest.recipe.auth.AuthDtos.RefreshRequest;
import com.devnest.recipe.auth.AuthDtos.SignupRequest;
import com.devnest.recipe.auth.AuthDtos.SignupResponse;
import com.devnest.recipe.auth.AuthDtos.TokenResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auth API (상세 설계 2단계 5쪽). logout만 인증 필수이고 나머지는 공개다(SecurityConfig).
 * 재설정 요청은 계정 존재 여부와 무관하게 항상 202로 답한다.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final CurrentUserProvider currentUserProvider;

    public AuthController(AuthService authService, CurrentUserProvider currentUserProvider) {
        this.authService = authService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(req));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        return ResponseEntity.ok(authService.refresh(req.refreshToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody LogoutRequest req) {
        authService.logout(currentUserProvider.currentUserId(), req.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<Void> requestPasswordReset(@Valid @RequestBody PasswordResetRequest req) {
        authService.requestPasswordReset(req.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest req) {
        authService.confirmPasswordReset(req.token(), req.newPassword());
        return ResponseEntity.ok().build();
    }
}
