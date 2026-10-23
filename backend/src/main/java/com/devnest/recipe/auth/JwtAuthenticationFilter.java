package com.devnest.recipe.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 인증 필터 (결정 6). Authorization: Bearer &lt;accessToken&gt;을 검증해
 * SecurityContext에 사용자 id(Long)를 principal로 설정한다. 구 X-User-Id 임시 어댑터를 대체한다.
 *
 * 검증에 실패하면 인증을 설정하지 않고 실패 코드를 요청 속성에 남긴다.
 * SecurityConfig의 인증 진입점이 그 코드를 읽어 401 응답 코드를 고른다
 * (만료 TOKEN_EXPIRED, 그 외 UNAUTHORIZED — 상세 설계 2단계 2쪽).
 * 토큰 서명이 유효해도 사용자가 없거나 ACTIVE가 아니면(탈퇴·비활성) 인증하지 않는다.
 * 계정 삭제 시 "토큰 전부 무효화"를 액세스 토큰에도 즉시 적용하기 위한 판정이다.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** 인증 진입점이 읽는 실패 코드 요청 속성 이름. */
    public static final String ERROR_CODE_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".errorCode";

    private final JwtTokenService jwtTokenService;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService, UserRepository userRepository) {
        this.jwtTokenService = jwtTokenService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring("Bearer ".length()).trim();
            try {
                Long userId = jwtTokenService.verifyAndGetUserId(token);
                boolean active = userRepository.findById(userId)
                        .map(u -> "ACTIVE".equals(u.getStatus()))
                        .orElse(false);
                if (active) {
                    var authentication = new UsernamePasswordAuthenticationToken(userId, null, List.of());
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                } else {
                    request.setAttribute(ERROR_CODE_ATTRIBUTE, "UNAUTHORIZED");
                }
            } catch (JwtTokenService.TokenValidationException e) {
                request.setAttribute(ERROR_CODE_ATTRIBUTE,
                        e.failure() == JwtTokenService.Failure.EXPIRED ? "TOKEN_EXPIRED" : "UNAUTHORIZED");
            }
        }
        filterChain.doFilter(request, response);
    }
}
