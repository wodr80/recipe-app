package com.devnest.recipe.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * 액세스 토큰(JWT, HS256) 발급·검증. 결정 6 / 상세 설계 2단계: 유효기간 30분.
 * 서명 키는 환경변수 JWT_SECRET(app.jwt.secret)으로만 주입한다. 고정 기본값을 두지 않고,
 * 비어 있거나 HS256 최소 길이(32바이트) 미만이면 기동 시점에 실패시킨다.
 */
@Service
public class JwtTokenService {

    /** 토큰 검증 실패 종류. 필터가 401 코드(TOKEN_EXPIRED / UNAUTHORIZED)로 나눠 답하기 위해 구분한다. */
    public enum Failure { EXPIRED, INVALID }

    public static class TokenValidationException extends RuntimeException {
        private final Failure failure;

        public TokenValidationException(Failure failure) {
            super(failure.name());
            this.failure = failure;
        }

        public Failure failure() {
            return failure;
        }
    }

    private final String secret;
    private final long accessTokenTtlSeconds;
    private SecretKey key;

    public JwtTokenService(@Value("${app.jwt.secret:}") String secret,
                           @Value("${app.jwt.access-token-ttl-seconds:1800}") long accessTokenTtlSeconds) {
        this.secret = secret;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    @PostConstruct
    void init() {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "app.jwt.secret(JWT_SECRET)이 비어 있습니다. 서명 키를 환경변수로 주입하세요.");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret은 HS256용으로 최소 32바이트가 필요합니다.");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    public long accessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    public String issueAccessToken(Long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(accessTokenTtlSeconds)))
                .signWith(key)
                .compact();
    }

    /** 검증에 성공하면 subject(사용자 id)를 돌려준다. 실패하면 TokenValidationException. */
    public Long verifyAndGetUserId(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Long.parseLong(claims.getSubject());
        } catch (ExpiredJwtException e) {
            throw new TokenValidationException(Failure.EXPIRED);
        } catch (JwtException | IllegalArgumentException e) {
            throw new TokenValidationException(Failure.INVALID);
        }
    }
}
