package com.devnest.recipe.auth;

import com.devnest.recipe.auth.AuthDtos.TokenResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * Auth의 트랜잭션 경계 전담 (다른 도메인의 TxService 분리와 같은 패턴).
 * 특히 리프레시 재사용 탐지 시의 "전부 무효화"는, 탐지 후 401 예외를 던져도
 * 롤백되지 않도록 반드시 자기 트랜잭션에서 커밋되어야 해서 여기에 둔다.
 */
@Service
public class AuthTxService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtTokenService jwtTokenService;
    private final long refreshTokenTtlDays;

    public AuthTxService(RefreshTokenRepository refreshTokenRepository,
                         JwtTokenService jwtTokenService,
                         @Value("${app.auth.refresh-token-ttl-days:14}") long refreshTokenTtlDays) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenTtlDays = refreshTokenTtlDays;
    }

    /** 리프레시 토큰 조회 결과. 엔티티를 트랜잭션 밖으로 내보내지 않기 위해 원시값만 담는다. */
    public record RefreshLookup(Kind kind, Long tokenId, Long userId, String userStatus) {
        public enum Kind { NOT_FOUND, REVOKED, EXPIRED, OK }
    }

    /** 제시된 리프레시 토큰의 상태를 읽기 트랜잭션 안에서 판정한다. */
    @Transactional(readOnly = true)
    public RefreshLookup lookupRefresh(String rawRefreshToken) {
        return refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex(rawRefreshToken))
                .map(t -> {
                    Long userId = t.getUser().getId();
                    if (t.getRevokedAt() != null) {
                        return new RefreshLookup(RefreshLookup.Kind.REVOKED, t.getId(), userId, null);
                    }
                    if (t.getExpiresAt().isBefore(LocalDateTime.now())) {
                        return new RefreshLookup(RefreshLookup.Kind.EXPIRED, t.getId(), userId, null);
                    }
                    return new RefreshLookup(RefreshLookup.Kind.OK, t.getId(), userId, t.getUser().getStatus());
                })
                .orElseGet(() -> new RefreshLookup(RefreshLookup.Kind.NOT_FOUND, null, null, null));
    }

    /** 토큰 쌍 발급 + 리프레시 해시 저장. */
    @Transactional
    public TokenResponse issueTokenPair(User user) {
        String rawRefresh = newOpaqueToken();
        refreshTokenRepository.save(new RefreshToken(
                user, TokenHasher.sha256Hex(rawRefresh),
                LocalDateTime.now().plusDays(refreshTokenTtlDays)));
        return new TokenResponse(
                jwtTokenService.issueAccessToken(user.getId()),
                rawRefresh,
                jwtTokenService.accessTokenTtlSeconds());
    }

    /** 교체 발급: 새 쌍을 발급하고 이전 토큰을 무효화 + replaced_by로 연결한다. */
    @Transactional
    public TokenResponse rotate(Long oldTokenId, Long userId) {
        RefreshToken stored = refreshTokenRepository.findById(oldTokenId)
                .orElseThrow(() -> new IllegalStateException("교체 대상 리프레시 토큰이 없음: id=" + oldTokenId));
        User user = stored.getUser();
        if (!user.getId().equals(userId)) {
            throw new IllegalStateException("교체 대상 토큰의 소유자가 다름: id=" + oldTokenId);
        }
        TokenResponse pair = issueTokenPair(user);
        RefreshToken fresh = refreshTokenRepository
                .findByTokenHash(TokenHasher.sha256Hex(pair.refreshToken()))
                .orElseThrow(() -> new IllegalStateException("방금 발급한 리프레시 토큰을 찾을 수 없음"));
        stored.setRevokedAt(LocalDateTime.now());
        stored.setReplacedBy(fresh);
        refreshTokenRepository.save(stored);
        return pair;
    }

    /** 사용자의 활성 리프레시 토큰 전부 무효화. 호출자가 이후 예외를 던져도 이 커밋은 유지된다. */
    @Transactional
    public void revokeAllActive(Long userId) {
        refreshTokenRepository.revokeAllActiveByUserId(userId, LocalDateTime.now());
    }

    static String newOpaqueToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
