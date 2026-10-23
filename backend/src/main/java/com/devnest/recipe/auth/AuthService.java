package com.devnest.recipe.auth;

import com.devnest.recipe.auth.AuthDtos.LoginRequest;
import com.devnest.recipe.auth.AuthDtos.SignupRequest;
import com.devnest.recipe.auth.AuthDtos.SignupResponse;
import com.devnest.recipe.auth.AuthDtos.TokenResponse;
import com.devnest.recipe.common.ApiException;
import com.devnest.recipe.common.ValidationFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 이메일+JWT 인증 (결정 6, 상세 설계 2단계 5쪽).
 * - 가입: User + UserIdentity(LOCAL, provider_subject=정규화 이메일) 생성. 이메일 중복 409 DUPLICATE_EMAIL.
 * - 로그인: BCrypt 대조. 실패는 사유를 구분하지 않고 401 INVALID_CREDENTIALS 하나로 답한다.
 * - 리프레시: 원문은 응답으로만 전달하고 DB에는 SHA-256 해시만 저장한다. 재발급은 교체 발급이며,
 *   무효화된 토큰의 재사용은 401 REFRESH_REUSED로 답하고 해당 사용자의 토큰을 전부 무효화한다(도난 대비).
 * - 재설정: 요청은 계정 존재와 무관하게 항상 접수(202, 컨트롤러)하고, 토큰은 해시만 저장한다.
 *
 * 명세가 정하지 않아 구현 기본값으로 정한 값 (Auth 단계 보고 참조):
 * 비밀번호 정책(8~72자, 문자 종류 2종 이상), 리프레시 유효기간 14일, 재설정 토큰 유효시간 30분.
 * 이메일 정규화는 trim + 소문자화다.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailSender mailSender;
    private final AuthTxService authTxService;
    private final long passwordResetTtlMinutes;

    public AuthService(UserRepository userRepository,
                       UserIdentityRepository identityRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordResetTokenRepository resetTokenRepository,
                       PasswordEncoder passwordEncoder,
                       PasswordResetMailSender mailSender,
                       AuthTxService authTxService,
                       @Value("${app.auth.password-reset-ttl-minutes:30}") long passwordResetTtlMinutes) {
        this.userRepository = userRepository;
        this.identityRepository = identityRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.authTxService = authTxService;
        this.passwordResetTtlMinutes = passwordResetTtlMinutes;
    }

    // ---------- 가입 / 로그인 ----------

    @Transactional
    public SignupResponse signup(SignupRequest req) {
        String email = normalizeEmail(req.email());
        validatePasswordPolicy(req.password());
        if (identityRepository.existsByProviderAndProviderSubject("LOCAL", email)) {
            throw duplicateEmail();
        }
        User user = userRepository.save(new User(req.displayName().trim(), "ACTIVE"));
        try {
            identityRepository.saveAndFlush(
                    new UserIdentity(user, "LOCAL", email, passwordEncoder.encode(req.password())));
        } catch (DataIntegrityViolationException e) {
            // 동시 가입 경합: UNIQUE(provider, provider_subject) 위반을 같은 코드로 변환한다.
            throw duplicateEmail();
        }
        return new SignupResponse(user.getId(), email, user.getDisplayName(), user.getCreatedAt());
    }

    @Transactional
    public TokenResponse login(LoginRequest req) {
        String email = normalizeEmail(req.email());
        UserIdentity identity = identityRepository
                .findByProviderAndProviderSubject("LOCAL", email)
                .orElseThrow(AuthService::invalidCredentials);
        User user = identity.getUser();
        if (!"ACTIVE".equals(user.getStatus())
                || identity.getPasswordHash() == null
                || !passwordEncoder.matches(req.password(), identity.getPasswordHash())) {
            throw invalidCredentials();
        }
        return authTxService.issueTokenPair(user);
    }

    // ---------- 리프레시 / 로그아웃 ----------

    /**
     * 교체 발급. 이 메서드 자체는 트랜잭션을 걸지 않는다:
     * 재사용 탐지 시의 전부 무효화는 401을 던지기 전에 별도 트랜잭션으로 커밋되어야
     * 롤백되지 않기 때문이다 (AuthTxService.revokeAllActive).
     */
    public TokenResponse refresh(String rawRefreshToken) {
        AuthTxService.RefreshLookup lookup = authTxService.lookupRefresh(rawRefreshToken);
        switch (lookup.kind()) {
            case NOT_FOUND -> throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "유효하지 않은 리프레시 토큰입니다.");
            case REVOKED -> {
                // 이미 무효화된 토큰의 재사용 = 탈취 가능성. 해당 사용자의 토큰을 전부 무효화한다.
                authTxService.revokeAllActive(lookup.userId());
                log.warn("무효화된 리프레시 토큰 재사용 탐지: userId={}", lookup.userId());
                throw new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_REUSED",
                        "이미 무효화된 리프레시 토큰입니다. 다시 로그인하세요.");
            }
            case EXPIRED -> throw new ApiException(HttpStatus.UNAUTHORIZED, "TOKEN_EXPIRED",
                    "리프레시 토큰이 만료됐습니다. 다시 로그인하세요.");
            case OK -> {
                if (!"ACTIVE".equals(lookup.userStatus())) {
                    throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                            "유효하지 않은 리프레시 토큰입니다.");
                }
                return authTxService.rotate(lookup.tokenId(), lookup.userId());
            }
        }
        throw new IllegalStateException("도달할 수 없는 분기");
    }

    /** 로그아웃: 본인 소유 리프레시 토큰이면 무효화한다. 대상이 없어도 성공으로 답한다(멱등). */
    @Transactional
    public void logout(Long userId, String rawRefreshToken) {
        refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex(rawRefreshToken))
                .filter(t -> t.getUser().getId().equals(userId))
                .filter(t -> t.getRevokedAt() == null)
                .ifPresent(t -> {
                    t.setRevokedAt(LocalDateTime.now());
                    refreshTokenRepository.save(t);
                });
    }

    // ---------- 비밀번호 재설정 ----------

    /**
     * 재설정 요청 접수. 계정이 없거나 ACTIVE가 아니면 아무것도 하지 않으며,
     * 호출자는 존재 여부와 무관하게 항상 같은 응답(202)을 돌려준다(계정 열거 방지).
     */
    @Transactional
    public void requestPasswordReset(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        identityRepository.findByProviderAndProviderSubject("LOCAL", email)
                .filter(i -> "ACTIVE".equals(i.getUser().getStatus()))
                .ifPresent(identity -> {
                    User user = identity.getUser();
                    LocalDateTime now = LocalDateTime.now();
                    resetTokenRepository.invalidateUnusedByUserId(user.getId(), now);
                    String rawToken = AuthTxService.newOpaqueToken();
                    resetTokenRepository.save(new PasswordResetToken(
                            user, TokenHasher.sha256Hex(rawToken), now.plusMinutes(passwordResetTtlMinutes)));
                    try {
                        mailSender.sendPasswordResetMail(email, rawToken);
                    } catch (RuntimeException e) {
                        // 발송 실패가 응답을 바꾸면 계정 존재가 새어 나간다. 접수 응답은 그대로 유지한다.
                        log.error("비밀번호 재설정 메일 발송 실패: userId={}", user.getId(), e);
                    }
                });
    }

    @Transactional
    public void confirmPasswordReset(String rawToken, String newPassword) {
        validatePasswordPolicy(newPassword);
        PasswordResetToken token = resetTokenRepository
                .findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .orElseThrow(() -> new ValidationFailedException("token", "유효하지 않은 재설정 토큰입니다."));
        LocalDateTime now = LocalDateTime.now();
        if (token.getUsedAt() != null || token.getExpiresAt().isBefore(now)) {
            throw new ValidationFailedException("token", "유효하지 않거나 만료된 재설정 토큰입니다.");
        }
        User user = token.getUser();
        UserIdentity identity = identityRepository.findByUser_IdAndProvider(user.getId(), "LOCAL")
                .orElseThrow(() -> new ValidationFailedException("token", "유효하지 않은 재설정 토큰입니다."));
        identity.setPasswordHash(passwordEncoder.encode(newPassword));
        identityRepository.save(identity);
        token.setUsedAt(now);
        resetTokenRepository.save(token);
        // 비밀번호가 바뀌었으므로 기존 세션(리프레시 토큰)은 전부 무효화한다.
        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
    }

    // ---------- 내부 ----------

    static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 비밀번호 정책 (명세 미확정 → 구현 기본값): 8~72자, 영문·숫자·특수문자 중 2종 이상.
     * 상한 72자는 BCrypt가 그 이상을 잘라서 처리하는 한계에 맞춘 값이다.
     */
    static void validatePasswordPolicy(String password) {
        if (password == null || password.length() < 8 || password.length() > 72) {
            throw new ValidationFailedException("password", "비밀번호는 8자 이상 72자 이하여야 합니다.");
        }
        int classes = 0;
        if (password.chars().anyMatch(Character::isLetter)) classes++;
        if (password.chars().anyMatch(Character::isDigit)) classes++;
        if (password.chars().anyMatch(c -> !Character.isLetterOrDigit(c))) classes++;
        if (classes < 2) {
            throw new ValidationFailedException("password", "비밀번호는 영문·숫자·특수문자 중 2종 이상을 포함해야 합니다.");
        }
    }

    private static ApiException duplicateEmail() {
        return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "이미 가입된 이메일입니다.");
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                "이메일 또는 비밀번호가 올바르지 않습니다.");
    }
}
