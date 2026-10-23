package com.devnest.recipe.auth;

/**
 * 현재 인증 사용자 id를 서비스 계층에 제공하는 포트.
 * 구현은 SecurityCurrentUserProvider이며, 인증은 JwtAuthenticationFilter(Bearer JWT)가 담당한다.
 */
public interface CurrentUserProvider {

    /** 인증된 사용자 id. 인증이 없으면 ApiException(401 UNAUTHORIZED). */
    Long currentUserId();
}
