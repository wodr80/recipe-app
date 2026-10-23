package com.devnest.recipe.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 토큰 원문을 DB에 저장하지 않기 위한 SHA-256 해시 유틸 (상세 설계 2단계: 리프레시·재설정
 * 토큰은 해시만 저장). 반환값은 CHAR(64)에 맞는 16진수 64자다.
 */
final class TokenHasher {

    private TokenHasher() {
    }

    static String sha256Hex(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 사용 불가", e);
        }
    }
}
