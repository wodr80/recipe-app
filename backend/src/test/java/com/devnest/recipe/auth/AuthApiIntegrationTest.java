package com.devnest.recipe.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Auth API 통합 테스트 (상세 설계 2단계 5쪽, 결정 6).
 * 가입→로그인→보호 엔드포인트, 리프레시 교체 발급·재사용 거부, 로그아웃, 비밀번호 재설정 전체 흐름.
 * 재설정 토큰은 실제 메일 대신 스텁(LoggingPasswordResetMailSender)의 발송 기록에서 꺼낸다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:mariadb://localhost/recipe_app_test?localSocket=/home/hatch/workspace/recipe-app/db/mariadb.sock",
        "spring.datasource.driver-class-name=org.mariadb.jdbc.Driver",
        "spring.datasource.username=root",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.MariaDBDialect",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.jwt.secret=test-only-jwt-secret-for-integration-tests-0123456789ab"
})
@AutoConfigureMockMvc
class AuthApiIntegrationTest {

    private static final String TEST_SECRET = "test-only-jwt-secret-for-integration-tests-0123456789ab";
    private static final String PASSWORD = "test-pass-1234";
    private static final String NEW_PASSWORD = "new-pass-5678";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private LoggingPasswordResetMailSender mailSender;

    private final ObjectMapper om = new ObjectMapper();

    private static final class Resp {
        private final int status;
        private final String body;

        Resp(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    private Resp execute(MockHttpServletRequestBuilder builder) throws Exception {
        MvcResult result = mvc.perform(builder).andReturn();
        return new Resp(result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private Resp post(String path, Object body, String accessToken) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.post(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        if (body != null) {
            builder.content(om.writeValueAsBytes(body));
        }
        return execute(builder);
    }

    private Resp get(String path, String accessToken) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.get(path);
        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        return execute(builder);
    }

    private JsonNode json(Resp res) throws Exception {
        assertNotNull(res.body, "응답 본문이 null");
        return om.readTree(res.body);
    }

    private static String uniqEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.local";
    }

    /** 가입하고 본문을 돌려준다 (201 검증 포함). */
    private JsonNode signup(String email, String password, String displayName) throws Exception {
        Resp res = post("/api/v1/auth/signup",
                Map.of("email", email, "password", password, "displayName", displayName), null);
        assertEquals(HttpStatus.CREATED.value(), res.status, "가입 실패: " + res.body);
        return json(res);
    }

    private JsonNode login(String email, String password) throws Exception {
        Resp res = post("/api/v1/auth/login", Map.of("email", email, "password", password), null);
        assertEquals(HttpStatus.OK.value(), res.status, "로그인 실패: " + res.body);
        return json(res);
    }

    // ---------- 케이스 1: 가입 → 로그인 → 보호 엔드포인트 ----------

    @Test
    void case1_signupLoginThenAccessProtected() throws Exception {
        String email = uniqEmail("auth-case1");
        JsonNode signed = signup(email, PASSWORD, "케이스1 사용자");
        assertEquals(email, signed.get("email").asText());
        assertEquals("케이스1 사용자", signed.get("displayName").asText());
        assertTrue(signed.get("id").asLong() > 0);

        JsonNode tokens = login(email, PASSWORD);
        assertEquals(1800, tokens.get("expiresInSec").asLong());
        String access = tokens.get("accessToken").asText();
        assertNotNull(tokens.get("refreshToken"));

        Resp me = get("/api/v1/me", access);
        assertEquals(HttpStatus.OK.value(), me.status, "본문: " + me.body);
        assertEquals(email, json(me).get("email").asText());
    }

    // ---------- 케이스 2: 토큰 없음 / X-User-Id 단독 / 잘못된 토큰 ----------

    @Test
    void case2_noTokenOrLegacyHeader_returns401() throws Exception {
        Resp noToken = get("/api/v1/recipes", null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), noToken.status);
        assertEquals("UNAUTHORIZED", json(noToken).get("code").asText());

        // 구 임시 어댑터(X-User-Id)는 더 이상 인증 수단이 아니다.
        Resp legacy = execute(MockMvcRequestBuilders.get("/api/v1/recipes").header("X-User-Id", "1"));
        assertEquals(HttpStatus.UNAUTHORIZED.value(), legacy.status, "본문: " + legacy.body);

        Resp garbage = get("/api/v1/recipes", "not-a-jwt");
        assertEquals(HttpStatus.UNAUTHORIZED.value(), garbage.status);
        assertEquals("UNAUTHORIZED", json(garbage).get("code").asText());
    }

    // ---------- 케이스 3: 만료된 액세스 토큰은 TOKEN_EXPIRED ----------

    @Test
    void case3_expiredAccessToken_returnsTokenExpired() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant past = Instant.now().minusSeconds(3600);
        String expired = Jwts.builder()
                .subject("1")
                .issuedAt(Date.from(past))
                .expiration(Date.from(past.plusSeconds(60)))
                .signWith(key)
                .compact();
        Resp res = get("/api/v1/recipes", expired);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), res.status);
        assertEquals("TOKEN_EXPIRED", json(res).get("code").asText());
    }

    // ---------- 케이스 4: 로그인 실패는 INVALID_CREDENTIALS 하나로 ----------

    @Test
    void case4_loginFailures_returnInvalidCredentials() throws Exception {
        String email = uniqEmail("auth-case4");
        signup(email, PASSWORD, "케이스4");

        Resp wrongPw = post("/api/v1/auth/login", Map.of("email", email, "password", "wrong-pass-999"), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), wrongPw.status);
        assertEquals("INVALID_CREDENTIALS", json(wrongPw).get("code").asText());

        Resp unknown = post("/api/v1/auth/login",
                Map.of("email", uniqEmail("auth-nobody"), "password", PASSWORD), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), unknown.status);
        assertEquals("INVALID_CREDENTIALS", json(unknown).get("code").asText());
    }

    // ---------- 케이스 5: 이메일 중복 409 (+정규화) ----------

    @Test
    void case5_duplicateEmail_returns409() throws Exception {
        String email = uniqEmail("auth-case5");
        signup(email, PASSWORD, "케이스5");

        Resp dup = post("/api/v1/auth/signup",
                Map.of("email", email, "password", PASSWORD, "displayName", "중복"), null);
        assertEquals(HttpStatus.CONFLICT.value(), dup.status);
        assertEquals("DUPLICATE_EMAIL", json(dup).get("code").asText());

        // 대문자만 다른 이메일도 정규화(소문자화) 기준으로 중복이다.
        // (공백이 낀 입력은 DTO의 @Email 검증에서 400으로 먼저 걸러진다.)
        Resp dupNormalized = post("/api/v1/auth/signup",
                Map.of("email", email.toUpperCase(), "password", PASSWORD, "displayName", "중복2"), null);
        assertEquals(HttpStatus.CONFLICT.value(), dupNormalized.status);
        assertEquals("DUPLICATE_EMAIL", json(dupNormalized).get("code").asText());
    }

    // ---------- 케이스 6: 비밀번호 정책 ----------

    @Test
    void case6_weakPassword_returns400() throws Exception {
        Resp tooShort = post("/api/v1/auth/signup",
                Map.of("email", uniqEmail("auth-case6a"), "password", "ab12", "displayName", "짧음"), null);
        assertEquals(HttpStatus.BAD_REQUEST.value(), tooShort.status);
        assertEquals("VALIDATION_FAILED", json(tooShort).get("code").asText());

        Resp singleClass = post("/api/v1/auth/signup",
                Map.of("email", uniqEmail("auth-case6b"), "password", "onlyletters", "displayName", "한종류"), null);
        assertEquals(HttpStatus.BAD_REQUEST.value(), singleClass.status);
        assertEquals("VALIDATION_FAILED", json(singleClass).get("code").asText());
    }

    // ---------- 케이스 7: 리프레시 회전 + 구 토큰 재사용 거부 ----------

    @Test
    void case7_refreshRotationAndReuseRejected() throws Exception {
        String email = uniqEmail("auth-case7");
        signup(email, PASSWORD, "케이스7");
        JsonNode first = login(email, PASSWORD);
        String oldRefresh = first.get("refreshToken").asText();

        Resp rotated = post("/api/v1/auth/refresh", Map.of("refreshToken", oldRefresh), null);
        assertEquals(HttpStatus.OK.value(), rotated.status, "본문: " + rotated.body);
        String newRefresh = json(rotated).get("refreshToken").asText();
        assertNotEquals(oldRefresh, newRefresh);

        // 교체된 구 토큰 재사용 → REFRESH_REUSED, 그리고 그 사용자의 새 토큰까지 전부 무효화된다.
        Resp reused = post("/api/v1/auth/refresh", Map.of("refreshToken", oldRefresh), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), reused.status);
        assertEquals("REFRESH_REUSED", json(reused).get("code").asText());

        Resp afterReuse = post("/api/v1/auth/refresh", Map.of("refreshToken", newRefresh), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), afterReuse.status);

        Resp unknown = post("/api/v1/auth/refresh", Map.of("refreshToken", "no-such-token"), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), unknown.status);
        assertEquals("UNAUTHORIZED", json(unknown).get("code").asText());
    }

    // ---------- 케이스 8: 로그아웃 후 리프레시 거부 ----------

    @Test
    void case8_logoutRevokesRefresh() throws Exception {
        String email = uniqEmail("auth-case8");
        signup(email, PASSWORD, "케이스8");
        JsonNode tokens = login(email, PASSWORD);
        String access = tokens.get("accessToken").asText();
        String refresh = tokens.get("refreshToken").asText();

        Resp logout = post("/api/v1/auth/logout", Map.of("refreshToken", refresh), access);
        assertEquals(HttpStatus.NO_CONTENT.value(), logout.status, "본문: " + logout.body);

        Resp after = post("/api/v1/auth/refresh", Map.of("refreshToken", refresh), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), after.status);
        assertEquals("REFRESH_REUSED", json(after).get("code").asText());

        // 로그아웃은 인증 필수다.
        Resp noAuth = post("/api/v1/auth/logout", Map.of("refreshToken", refresh), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), noAuth.status);
    }

    // ---------- 케이스 9: 비밀번호 재설정 전체 흐름 ----------

    @Test
    void case9_passwordResetFlow() throws Exception {
        String email = uniqEmail("auth-case9");
        signup(email, PASSWORD, "케이스9");
        JsonNode before = login(email, PASSWORD);
        String refreshBefore = before.get("refreshToken").asText();

        // 존재하지 않는 이메일도 항상 202 (계정 열거 방지)
        Resp unknownReq = post("/api/v1/auth/password-reset/request",
                Map.of("email", uniqEmail("auth-ghost")), null);
        assertEquals(HttpStatus.ACCEPTED.value(), unknownReq.status);

        Resp req = post("/api/v1/auth/password-reset/request", Map.of("email", email), null);
        assertEquals(HttpStatus.ACCEPTED.value(), req.status);

        String rawToken = mailSender.sentMails().stream()
                .filter(m -> m.toEmail().equals(email))
                .reduce((a, b) -> b)
                .orElseThrow(() -> new AssertionError("재설정 메일 스텁 기록이 없음"))
                .rawToken();

        Resp wrongToken = post("/api/v1/auth/password-reset/confirm",
                Map.of("token", "bogus-token-value", "newPassword", NEW_PASSWORD), null);
        assertEquals(HttpStatus.BAD_REQUEST.value(), wrongToken.status);

        Resp confirm = post("/api/v1/auth/password-reset/confirm",
                Map.of("token", rawToken, "newPassword", NEW_PASSWORD), null);
        assertEquals(HttpStatus.OK.value(), confirm.status, "본문: " + confirm.body);

        // 토큰 재사용 불가
        Resp reuse = post("/api/v1/auth/password-reset/confirm",
                Map.of("token", rawToken, "newPassword", "another-pass-1"), null);
        assertEquals(HttpStatus.BAD_REQUEST.value(), reuse.status);

        // 구 비밀번호 거부, 새 비밀번호 허용
        Resp oldLogin = post("/api/v1/auth/login", Map.of("email", email, "password", PASSWORD), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), oldLogin.status);
        login(email, NEW_PASSWORD);

        // 재설정 전에 발급된 리프레시 토큰은 전부 무효화됐다
        Resp refreshOld = post("/api/v1/auth/refresh", Map.of("refreshToken", refreshBefore), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), refreshOld.status);
    }
}
