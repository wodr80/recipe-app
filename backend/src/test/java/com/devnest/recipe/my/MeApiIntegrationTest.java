package com.devnest.recipe.my;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * My/계정 API 통합 테스트 (상세 설계 2단계 13쪽).
 * 모든 케이스가 실제 가입으로 만든 전용 사용자를 쓴다 — 시드 사용자를 오염시키지 않기 위해서다.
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
class MeApiIntegrationTest {

    private static final String PASSWORD = "test-pass-1234";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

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

    private Resp call(String method, String path, Object body, String accessToken) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders
                .request(org.springframework.http.HttpMethod.valueOf(method), path)
                .contentType(MediaType.APPLICATION_JSON);
        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        if (body != null) {
            builder.content(om.writeValueAsBytes(body));
        }
        return execute(builder);
    }

    private JsonNode json(Resp res) throws Exception {
        return om.readTree(res.body);
    }

    /** 전용 사용자를 가입·로그인시키고 액세스 토큰을 돌려준다. */
    private String newUserToken(String tag, String displayName) throws Exception {
        String email = tag + "-" + System.nanoTime() + "@test.local";
        Resp signup = call("POST", "/api/v1/auth/signup",
                Map.of("email", email, "password", PASSWORD, "displayName", displayName), null);
        assertEquals(HttpStatus.CREATED.value(), signup.status, "가입 실패: " + signup.body);
        Resp login = call("POST", "/api/v1/auth/login",
                Map.of("email", email, "password", PASSWORD), null);
        assertEquals(HttpStatus.OK.value(), login.status, "로그인 실패: " + login.body);
        return json(login).get("accessToken").asText();
    }

    // ---------- 케이스 1: 내 정보 조회·표시 이름 수정 ----------

    @Test
    void case1_getAndUpdateMe() throws Exception {
        String token = newUserToken("me-case1", "원래 이름");

        Resp me = call("GET", "/api/v1/me", null, token);
        assertEquals(HttpStatus.OK.value(), me.status, "본문: " + me.body);
        JsonNode body = json(me);
        assertEquals("원래 이름", body.get("displayName").asText());
        assertTrue(body.get("email").asText().startsWith("me-case1-"));
        assertNotNull(body.get("createdAt"));

        Resp patched = call("PATCH", "/api/v1/me", Map.of("displayName", "바뀐 이름"), token);
        assertEquals(HttpStatus.OK.value(), patched.status, "본문: " + patched.body);
        assertEquals("바뀐 이름", json(patched).get("displayName").asText());

        Resp blank = call("PATCH", "/api/v1/me", Map.of("displayName", "  "), token);
        assertEquals(HttpStatus.BAD_REQUEST.value(), blank.status);

        Resp noAuth = call("GET", "/api/v1/me", null, null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), noAuth.status);
    }

    // ---------- 케이스 2: 마이 탭 요약 ----------

    @Test
    void case2_summaryCounts() throws Exception {
        String token = newUserToken("me-case2", "요약 사용자");

        Resp empty = call("GET", "/api/v1/me/summary", null, token);
        assertEquals(HttpStatus.OK.value(), empty.status);
        JsonNode emptyBody = json(empty);
        assertEquals(0, emptyBody.get("recipeCount").asLong());
        assertEquals(0, emptyBody.get("cookingLogCount").asLong());
        assertEquals(0, emptyBody.get("recipeCountByStatus").get("DRAFT").asLong());

        // 레시피 1개 생성 (시드 재료 1=돼지고기 사용, DRAFT 상태)
        Map<String, Object> recipeBody = Map.of(
                "title", "ME-CASE2-" + System.nanoTime(),
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", 1,
                "mainWeightG", 300,
                "ingredients", List.of(
                        Map.of("ingredientId", 1, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0)),
                "steps", List.of(Map.of("stepNo", 1, "content", "볶는다")),
                "tags", List.of("통합테스트"));
        Resp created = call("POST", "/api/v1/recipes", recipeBody, token);
        assertEquals(HttpStatus.CREATED.value(), created.status, "본문: " + created.body);

        Resp summary = call("GET", "/api/v1/me/summary", null, token);
        JsonNode body = json(summary);
        assertEquals(1, body.get("recipeCount").asLong());
        assertEquals(1, body.get("recipeCountByStatus").get("DRAFT").asLong());
        assertEquals(0, body.get("recipeCountByStatus").get("READY").asLong());
        assertEquals(0, body.get("recipeCountByStatus").get("URL_ONLY").asLong());
    }

    // ---------- 케이스 3: 내보내기는 예약 엔드포인트 501 ----------

    @Test
    void case3_exportReturns501() throws Exception {
        String token = newUserToken("me-case3", "내보내기 사용자");
        Resp res = call("GET", "/api/v1/me/export", null, token);
        assertEquals(HttpStatus.NOT_IMPLEMENTED.value(), res.status, "본문: " + res.body);
        assertEquals("NOT_IMPLEMENTED", json(res).get("code").asText());
    }

    // ---------- 케이스 4: 계정 삭제 요청 → 로그인·접근 거부 + 데이터 소프트 삭제 ----------

    @Test
    void case4_deleteRequest() throws Exception {
        String email = "me-case4-" + System.nanoTime() + "@test.local";
        Resp signup = call("POST", "/api/v1/auth/signup",
                Map.of("email", email, "password", PASSWORD, "displayName", "탈퇴 사용자"), null);
        assertEquals(HttpStatus.CREATED.value(), signup.status);
        long userId = json(signup).get("id").asLong();

        Resp login = call("POST", "/api/v1/auth/login",
                Map.of("email", email, "password", PASSWORD), null);
        String token = json(login).get("accessToken").asText();
        String refresh = json(login).get("refreshToken").asText();

        Map<String, Object> recipeBody = Map.of(
                "title", "ME-CASE4-" + System.nanoTime(),
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", 1,
                "mainWeightG", 300,
                "ingredients", List.of(
                        Map.of("ingredientId", 1, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0)),
                "steps", List.of(Map.of("stepNo", 1, "content", "볶는다")),
                "tags", List.of("통합테스트"));
        Resp created = call("POST", "/api/v1/recipes", recipeBody, token);
        assertEquals(HttpStatus.CREATED.value(), created.status, "본문: " + created.body);
        long recipeId = json(created).get("id").asLong();

        Resp del = call("POST", "/api/v1/me/delete-request", null, token);
        assertEquals(HttpStatus.OK.value(), del.status, "본문: " + del.body);
        assertEquals("DELETED", json(del).get("status").asText());

        // 같은 액세스 토큰으로의 접근도 즉시 막힌다 (토큰 전부 무효화)
        Resp afterAccess = call("GET", "/api/v1/me", null, token);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), afterAccess.status);

        // 리프레시·재로그인 모두 거부
        Resp refreshAfter = call("POST", "/api/v1/auth/refresh", Map.of("refreshToken", refresh), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), refreshAfter.status);
        Resp loginAfter = call("POST", "/api/v1/auth/login",
                Map.of("email", email, "password", PASSWORD), null);
        assertEquals(HttpStatus.UNAUTHORIZED.value(), loginAfter.status);
        assertEquals("INVALID_CREDENTIALS", json(loginAfter).get("code").asText());

        // DB 상태: users DELETED + deleted_at, 레시피 소프트 삭제
        String status = jdbc.queryForObject(
                "SELECT status FROM users WHERE id = ?", String.class, userId);
        assertEquals("DELETED", status);
        Integer recipeDeleted = jdbc.queryForObject(
                "SELECT CASE WHEN deleted_at IS NULL THEN 0 ELSE 1 END FROM recipe WHERE id = ?",
                Integer.class, recipeId);
        assertEquals(1, recipeDeleted);
    }
}
