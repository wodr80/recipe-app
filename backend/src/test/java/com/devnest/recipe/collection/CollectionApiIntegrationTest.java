package com.devnest.recipe.collection;

import com.devnest.recipe.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Collection API 통합 테스트 (다른 도메인과 같은 구성: MockMvc + MariaDB 유닉스 소켓).
 * 명세(상세 설계 2단계 12쪽)의 Collection은 SNS URL "수집"이다:
 * URL 저장으로 recipe가 URL_ONLY로 생성되고, 서버는 외부 URL에 접속하지 않는다.
 * 사용자 컬렉션(폴더) CRUD는 명세·DDL 모두에 없어 이 테스트 범위에도 없다.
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
class CollectionApiIntegrationTest {

    private static final long OWNER = 1L;
    private static final long OTHER = 2L;
    private static final long PORK = 1L;
    private static final long SUGAR = 2L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper om = new ObjectMapper();

    private static final class Resp {
        private final HttpStatus status;
        private final String body;

        Resp(int status, String body) {
            this.status = HttpStatus.valueOf(status);
            this.body = body;
        }

        HttpStatus getStatusCode() { return status; }
        String getBody() { return body; }
    }

    private Resp execute(MockHttpServletRequestBuilder builder) throws Exception {
        MvcResult result = mvc.perform(builder).andReturn();
        return new Resp(result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private Resp request(HttpMethod method, long userId, String path, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + TestAuth.accessToken(mvc, om, userId));
        if (body != null) {
            builder.content(om.writeValueAsBytes(body));
        }
        return execute(builder);
    }

    private Resp post(long userId, String path, Object body) throws Exception {
        return request(HttpMethod.POST, userId, path, body);
    }

    private Resp get(long userId, String path) throws Exception {
        return request(HttpMethod.GET, userId, path, null);
    }

    private JsonNode json(Resp res) throws Exception {
        return om.readTree(res.getBody());
    }

    private static String uniq(String prefix) {
        return prefix + "-" + System.nanoTime();
    }

    private long saveUrl(long userId, String url, String title) throws Exception {
        Resp res = post(userId, "/api/v1/collections/url", Map.of("url", url, "title", title));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "URL 저장 실패: " + res.getBody());
        return json(res).get("id").asLong();
    }

    // ---------- 케이스 1: URL 저장 -> URL_ONLY 생성 + 수집 상태 조회 ----------

    @Test
    void case1_saveUrlAndStatus() throws Exception {
        String url = "https://example.com/recipes/" + uniq("u");
        Resp res = post(OWNER, "/api/v1/collections/url", Map.of("url", url, "title", uniq("수집레시피")));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "URL 저장 실패: " + res.getBody());
        JsonNode created = json(res);
        long recipeId = created.get("id").asLong();
        assertEquals("URL_ONLY", created.get("status").asText());
        assertEquals("SNS_URL", created.get("sourceType").asText());
        assertEquals(url, created.get("sourceUrl").asText());
        assertTrue(created.get("needsStructuring").asBoolean(), "URL_ONLY는 구조화 필요여야 함");
        assertEquals(0, created.get("currentVersionNo").asInt(), "URL 저장은 버전을 만들지 않는다");

        Integer versionRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM recipe_version WHERE recipe_id = ?", Integer.class, recipeId);
        assertEquals(0, versionRows.intValue(), "URL_ONLY에는 버전 행이 없어야 함");

        Resp status = get(OWNER, "/api/v1/recipes/" + recipeId + "/collection-status");
        assertEquals(HttpStatus.OK, status.getStatusCode(), "상태 조회 실패: " + status.getBody());
        JsonNode st = json(status);
        assertEquals(recipeId, st.get("recipeId").asLong());
        assertEquals(url, st.get("sourceUrl").asText());
        assertEquals("URL_ONLY", st.get("status").asText());
        assertTrue(st.get("needsStructuring").asBoolean());
    }

    // ---------- 케이스 2: 구조화 시작 전이 + 반복 호출은 409 ----------

    @Test
    void case2_startStructuringTransition() throws Exception {
        long recipeId = saveUrl(OWNER, "https://example.com/" + uniq("s"), uniq("전이대상"));

        Resp started = post(OWNER, "/api/v1/recipes/" + recipeId + "/start-structuring", null);
        assertEquals(HttpStatus.OK, started.getStatusCode(), "구조화 시작 실패: " + started.getBody());
        JsonNode body = json(started);
        assertEquals("DRAFT", body.get("status").asText());
        assertFalse(body.get("needsStructuring").asBoolean());

        // 전이 후에도 버전은 생기지 않는다 (명세는 전이만 정의; 초안은 SC-09 저장 단계의 몫)
        Integer versionRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM recipe_version WHERE recipe_id = ?", Integer.class, recipeId);
        assertEquals(0, versionRows.intValue(), "start-structuring은 초안 버전을 만들지 않는다");

        Resp status = get(OWNER, "/api/v1/recipes/" + recipeId + "/collection-status");
        assertEquals("DRAFT", json(status).get("status").asText());
        assertFalse(json(status).get("needsStructuring").asBoolean());

        // 이미 DRAFT인 레시피에 다시 호출하면 상태 전이 위반 409
        Resp again = post(OWNER, "/api/v1/recipes/" + recipeId + "/start-structuring", null);
        assertEquals(HttpStatus.CONFLICT, again.getStatusCode(), "반복 호출: " + again.getBody());
        JsonNode err = json(again);
        assertEquals("INVALID_STATE", err.get("code").asText());
        assertEquals("DRAFT", err.get("details").get("recipeStatus").asText());
    }

    // ---------- 케이스 3: 직접 등록 레시피(DRAFT)에 구조화 시작 -> 409 ----------

    @Test
    void case3_directRecipeStartStructuringConflict() throws Exception {
        Map<String, Object> recipeBody = Map.of(
                "title", uniq("직접등록"),
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "mainWeightG", 300,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G", "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP", "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "볶는다")),
                "tags", List.of());
        Resp created = post(OWNER, "/api/v1/recipes", recipeBody);
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "직접 등록 실패: " + created.getBody());
        long recipeId = json(created).get("id").asLong();

        Resp res = post(OWNER, "/api/v1/recipes/" + recipeId + "/start-structuring", null);
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode(), "DRAFT 구조화 시작: " + res.getBody());
        assertEquals("INVALID_STATE", json(res).get("code").asText());
    }

    // ---------- 케이스 4: 타인의 수집 레시피는 존재 은닉 404 ----------

    @Test
    void case4_otherUser404() throws Exception {
        long recipeId = saveUrl(OWNER, "https://example.com/" + uniq("o"), uniq("남의수집"));

        assertEquals(HttpStatus.NOT_FOUND,
                get(OTHER, "/api/v1/recipes/" + recipeId + "/collection-status").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                post(OTHER, "/api/v1/recipes/" + recipeId + "/start-structuring", null).getStatusCode());
        // 타인의 전이 시도가 상태를 바꾸지 않았는지 소유자 조회로 확인
        Resp status = get(OWNER, "/api/v1/recipes/" + recipeId + "/collection-status");
        assertEquals("URL_ONLY", json(status).get("status").asText());

        // 없는 레시피도 같은 404 (존재 은닉)
        assertEquals(HttpStatus.NOT_FOUND,
                get(OWNER, "/api/v1/recipes/999999/collection-status").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                post(OWNER, "/api/v1/recipes/999999/start-structuring", null).getStatusCode());
    }

    // ---------- 케이스 5: URL 저장 검증 오류 ----------

    @Test
    void case5_saveUrlValidation() throws Exception {
        Resp noUrl = post(OWNER, "/api/v1/collections/url", Map.of("title", "제목만"));
        assertEquals(HttpStatus.BAD_REQUEST, noUrl.getStatusCode(), "url 누락: " + noUrl.getBody());
        assertEquals("VALIDATION_FAILED", json(noUrl).get("code").asText());
        assertTrue(json(noUrl).get("details").has("url"));

        Resp noTitle = post(OWNER, "/api/v1/collections/url", Map.of("url", "https://example.com/x"));
        assertEquals(HttpStatus.BAD_REQUEST, noTitle.getStatusCode(), "title 누락: " + noTitle.getBody());
        assertTrue(json(noTitle).get("details").has("title"));

        // 빈 본문도 검증 오류로 답한다 (500 아님)
        Resp empty = post(OWNER, "/api/v1/collections/url", null);
        assertEquals(HttpStatus.BAD_REQUEST, empty.getStatusCode(), "빈 본문: " + empty.getBody());
    }
}
