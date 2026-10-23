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
 * 임시 인증 어댑터: X-User-Id 헤더(숫자)를 읽어 SecurityContext에 인증을 설정한다.
 * 헤더가 없거나 숫자가 아니면 인증을 설정하지 않으며, 이후 인가 단계에서 401이 반환된다.
 * JWT 인증이 구현되면 이 필터는 교체된다 (README의 '임시 인증' 절 참조).
 */
@Component
public class XUserIdAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-User-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        if (header != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Long userId = Long.parseLong(header.trim());
                var authentication = new UsernamePasswordAuthenticationToken(userId, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (NumberFormatException ignored) {
                // 숫자가 아닌 헤더는 인증 없음으로 취급한다.
            }
        }
        filterChain.doFilter(request, response);
    }
}
