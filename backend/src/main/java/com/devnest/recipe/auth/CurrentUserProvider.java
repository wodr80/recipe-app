package com.devnest.recipe.auth;

/**
 * 현재 인증 사용자 id를 서비스 계층에 제공하는 포트.
 * 임시 구현은 X-User-Id 헤더 인증(SecurityCurrentUserProvider)이며,
 * JWT 도입 시 구현체만 교체한다.
 */
public interface CurrentUserProvider {

    /** 인증된 사용자 id. 인증이 없으면 ApiException(401 UNAUTHORIZED). */
    Long currentUserId();
}
