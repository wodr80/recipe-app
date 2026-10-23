package com.devnest.recipe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 통합 테스트 공용 인증 헬퍼 (JWT 전환 후).
 * 시드 사용자 1=소유자 / 2=타인으로 실제 POST /auth/login을 호출해 액세스 토큰을 받아 캐시한다.
 * 이메일·비밀번호는 seed-test.sql의 user_identity 픽스처와 짝을 이루는 테스트 전용 값이다.
 * 테스트 전용 백도어는 두지 않는다 — 모든 통합 테스트가 실제 가입·로그인 경로를 거친다.
 */
public final class TestAuth {

    public static final String OWNER_EMAIL = "owner@test.local";
    public static final String OWNER_PASSWORD = "testOwner123";
    public static final String OTHER_EMAIL = "other@test.local";
    public static final String OTHER_PASSWORD = "testOther123";

    private static final Map<Long, String> CACHE = new ConcurrentHashMap<>();

    private TestAuth() {
    }

    public static String accessToken(MockMvc mvc, ObjectMapper om, long userId) throws Exception {
        String cached = CACHE.get(userId);
        if (cached != null) {
            return cached;
        }
        synchronized (CACHE) {
            cached = CACHE.get(userId);
            if (cached != null) {
                return cached;
            }
            JsonNode tokens = login(mvc, om, emailOf(userId), passwordOf(userId));
            String token = tokens.get("accessToken").asText();
            CACHE.put(userId, token);
            return token;
        }
    }

    /** 로그인하고 토큰 쌍 JSON(accessToken/refreshToken/expiresInSec)을 돌려준다. */
    public static JsonNode login(MockMvc mvc, ObjectMapper om, String email, String password) throws Exception {
        MvcResult result = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsBytes(Map.of("email", email, "password", password))))
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(200, result.getResponse().getStatus(), "테스트 로그인 실패: " + body);
        return om.readTree(body);
    }

    public static String emailOf(long userId) {
        return userId == 1L ? OWNER_EMAIL : OTHER_EMAIL;
    }

    public static String passwordOf(long userId) {
        return userId == 1L ? OWNER_PASSWORD : OTHER_PASSWORD;
    }
}
