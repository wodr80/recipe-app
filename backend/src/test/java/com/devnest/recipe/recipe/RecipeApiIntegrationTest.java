package com.devnest.recipe.recipe;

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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Recipe API 통합 테스트 (MockMvc 인메모리 디스패치 + 실제 DB recipe_app_test).
 * 실제 소켓 HTTP 대신 MockMvc를 쓰는 이유: 이 VM에서는 exec 자식 JVM의 루프백 TCP도
 * 런타임 가드에 차단돼 TestRestTemplate 요청이 Connection reset으로 실패한다.
 * MVC 스택·보안 필터 체인·DB(유닉스 소켓)는 실제 구성 그대로 검증한다.
 * 시드: backend/src/test/resources/seed-test.sql
 *   users 1=소유자, 2=타인 / ingredient 1=돼지고기, 2=설탕(TBSP 12g), 3=간장(TBSP 17g), conversion_version=1
 * 각 테스트는 고유 접두사 제목으로 독립 데이터를 만든다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        // 이 VM에서는 exec 자식 JVM의 TCP가 런타임 가드에 차단되어, 테스트만 MariaDB 유닉스 소켓으로 접속한다.
        // (운영 application.yaml의 MySQL TCP 설정은 그대로 둔다)
        "spring.datasource.url=jdbc:mariadb://localhost/recipe_app_test?localSocket=/home/hatch/workspace/recipe-app/db/mariadb.sock",
        "spring.datasource.driver-class-name=org.mariadb.jdbc.Driver",
        "spring.datasource.username=root",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.MariaDBDialect",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.jwt.secret=test-only-jwt-secret-for-integration-tests-0123456789ab"
})
@AutoConfigureMockMvc
class RecipeApiIntegrationTest {

    private static final long OWNER = 1L;
    private static final long OTHER = 2L;
    private static final long PORK = 1L;
    private static final long SUGAR = 2L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper om = new ObjectMapper();

    /** ResponseEntity 대신 쓰는 최소 응답 홀더(상태 + 본문). */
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

    // ---------- 헬퍼 ----------

    private Resp execute(MockHttpServletRequestBuilder builder) throws Exception {
        MvcResult result = mvc.perform(builder).andReturn();
        return new Resp(result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode json(Resp res) throws Exception {
        assertNotNull(res.getBody(), "응답 본문이 null: status=" + res.getStatusCode());
        return om.readTree(res.getBody());
    }

    private static String uniq(String prefix) {
        return prefix + "-" + System.nanoTime();
    }

    /** 기본 생성 본문: STIR_FRY_GRILL, mainWeightG=300, 재료 2개(돼지고기 300G 메인, 설탕 2 TBSP), 순서 1개, 태그 1개. */
    private Map<String, Object> createBody(String title) {
        return Map.of(
                "title", title,
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "mainWeightG", 300,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "돼지고기를 볶는다")),
                "tags", List.of("통합테스트"));
    }

    private Map<String, Object> versionBody(int lockVersion) {
        return Map.of(
                "lockVersion", lockVersion,
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "mainWeightG", 300,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 3, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "돼지고기를 볶는다")));
    }

    private MockHttpServletRequestBuilder request(HttpMethod method, String path, Long userId,
                                                    Object body) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, path)
                .contentType(MediaType.APPLICATION_JSON);
        if (userId != null) {
            builder.header("Authorization", "Bearer " + TestAuth.accessToken(mvc, om, userId));
        }
        if (body != null) {
            builder.content(om.writeValueAsBytes(body));
        }
        return builder;
    }

    private Resp post(long userId, String path, Object body) throws Exception {
        return execute(request(HttpMethod.POST, path, userId, body));
    }

    private Resp get(long userId, String path) throws Exception {
        return execute(request(HttpMethod.GET, path, userId, null));
    }

    private Resp patch(long userId, String path, Object body) throws Exception {
        return execute(request(HttpMethod.PATCH, path, userId, body));
    }

    private Resp delete(long userId, String path) throws Exception {
        return execute(request(HttpMethod.DELETE, path, userId, null));
    }

    /** 생성하고 id를 돌려준다 (201 검증 포함). */
    private long createRecipe(long userId, String title) throws Exception {
        Resp res = post(userId, "/api/v1/recipes", createBody(title));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "생성 실패: " + res.getBody());
        return json(res).get("id").asLong();
    }

    private JsonNode detail(long userId, long id) throws Exception {
        Resp res = get(userId, "/api/v1/recipes/" + id);
        assertEquals(HttpStatus.OK, res.getStatusCode(), "상세 조회 실패: " + res.getBody());
        return json(res);
    }

    // ---------- 케이스 0: 무인증 401 ----------

    @Test
    void case0_noHeader_returns401() throws Exception {
        Resp res = execute(request(HttpMethod.GET, "/api/v1/recipes", null, null));
        assertEquals(HttpStatus.UNAUTHORIZED, res.getStatusCode(), "본문: " + res.getBody());
    }

    // ---------- 케이스 1: 생성 → 상세 ----------

    @Test
    void case1_createThenDetail() throws Exception {
        String title = uniq("IT-CASE1-제육볶음");
        Resp created = post(OWNER, "/api/v1/recipes", createBody(title));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "본문: " + created.getBody());
        JsonNode body = json(created);
        assertEquals(title, body.get("title").asText());
        assertEquals("DRAFT", body.get("status").asText());
        assertEquals(0, body.get("currentVersionNo").asInt());
        long id = body.get("id").asLong();

        // 생성 응답 draftVersion 재료 + standardG (설탕 2 TBSP x 12g = 24)
        JsonNode draft = body.get("draftVersion");
        assertNotNull(draft, "draftVersion 없음: " + body);
        assertFalse(draft.isNull(), "draftVersion이 null: " + body);
        assertEquals(2, draft.get("ingredients").size());
        JsonNode sugar = null;
        for (JsonNode ing : draft.get("ingredients")) {
            if (ing.get("ingredientId").asLong() == SUGAR) {
                sugar = ing;
            }
        }
        assertNotNull(sugar, "설탕 재료 없음: " + draft);
        assertEquals(0, new BigDecimal("24").compareTo(new BigDecimal(sugar.get("standardG").asText())),
                "설탕 standardG 기대 24, 실제 " + sugar.get("standardG"));

        // GET 상세
        JsonNode detail = detail(OWNER, id);
        assertEquals("DRAFT", detail.get("status").asText());
        assertEquals(0, detail.get("currentVersionNo").asInt());
        assertNotNull(detail.get("draftVersion"));
        assertFalse(detail.get("draftVersion").isNull());
        assertEquals(2, detail.get("draftVersion").get("ingredients").size());
        assertEquals(1, detail.get("draftVersion").get("steps").size());
        boolean hasTag = false;
        for (JsonNode t : detail.get("tags")) {
            if ("통합테스트".equals(t.asText())) {
                hasTag = true;
            }
        }
        assertTrue(hasTag, "태그 없음: " + detail.get("tags"));
    }

    // ---------- 케이스 2: 버전 증가 ----------

    @Test
    void case2_confirmThenCreateVersion() throws Exception {
        String title = uniq("IT-CASE2-버전증가");
        long id = createRecipe(OWNER, title);

        Resp confirmed = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());
        JsonNode confirmedBody = json(confirmed);
        assertEquals("READY", confirmedBody.get("status").asText());
        assertEquals(1, confirmedBody.get("currentVersionNo").asInt());

        JsonNode before = detail(OWNER, id);
        int lockVersion = before.get("lockVersion").asInt();

        Resp v2 = post(OWNER, "/api/v1/recipes/" + id + "/versions", versionBody(lockVersion));
        assertEquals(HttpStatus.CREATED, v2.getStatusCode(), "버전 생성 실패: " + v2.getBody());
        assertEquals(2, json(v2).get("currentVersionNo").asInt());

        Resp versionsRes = get(OWNER, "/api/v1/recipes/" + id + "/versions");
        assertEquals(HttpStatus.OK, versionsRes.getStatusCode(), "버전 목록 실패: " + versionsRes.getBody());
        JsonNode versions = json(versionsRes);
        assertTrue(versions.isArray(), "버전 목록이 배열 아님: " + versions);
        assertEquals(2, versions.size(), "버전 목록: " + versions);
        assertEquals(2, versions.get(0).get("versionNo").asInt());
        assertEquals(1, versions.get(1).get("versionNo").asInt());

        JsonNode after = detail(OWNER, id);
        assertEquals(2, after.get("currentVersionNo").asInt());
        assertNotNull(after.get("currentVersion"));
        assertFalse(after.get("currentVersion").isNull());
        assertEquals(2, after.get("currentVersion").get("versionNo").asInt());
    }

    // ---------- 케이스 3: 동시 버전 생성 ----------

    @Test
    void case3_concurrentVersionCreate() throws Exception {
        String title = uniq("IT-CASE3-동시버전");
        long id = createRecipe(OWNER, title);
        Resp confirmed = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());

        int lockVersion = detail(OWNER, id).get("lockVersion").asInt();
        Map<String, Object> body = versionBody(lockVersion);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    Resp r = post(OWNER, "/api/v1/recipes/" + id + "/versions", body);
                    return r.getStatusCode().value();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "스레드 준비 실패");
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get(60, TimeUnit.SECONDS));
            }

            long created = statuses.stream().filter(s -> s == 201).count();
            long conflicts = statuses.stream().filter(s -> s == 409).count();
            assertTrue((created == 2) || (created == 1 && conflicts == 1),
                    "허용 결과는 (201,201) 또는 (201,409)뿐, 실제: " + statuses);

            int expectedCurrent = created == 2 ? 3 : 2;
            JsonNode after = detail(OWNER, id);
            assertEquals(expectedCurrent, after.get("currentVersionNo").asInt(),
                    "상태 " + statuses + " 와 currentVersionNo 불일치");

            JsonNode versions = json(get(OWNER, "/api/v1/recipes/" + id + "/versions"));
            assertEquals(expectedCurrent, versions.size(),
                    "상태 " + statuses + " 와 버전 목록 건수 불일치: " + versions);
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- 케이스 4: 타인 접근 404 ----------

    @Test
    void case4_otherUserGets404() throws Exception {
        String title = uniq("IT-CASE4-타인접근");
        long id = createRecipe(OWNER, title);
        Resp confirmed = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());
        int lockVersion = detail(OWNER, id).get("lockVersion").asInt();

        Resp getRes = get(OTHER, "/api/v1/recipes/" + id);
        assertEquals(HttpStatus.NOT_FOUND, getRes.getStatusCode(), "타인 GET: " + getRes.getBody());

        Resp patchRes = patch(OTHER, "/api/v1/recipes/" + id,
                Map.<String, Object>of("title", "남의것수정", "lockVersion", lockVersion));
        assertEquals(HttpStatus.NOT_FOUND, patchRes.getStatusCode(), "타인 PATCH: " + patchRes.getBody());

        Resp versionRes = post(OTHER, "/api/v1/recipes/" + id + "/versions", versionBody(lockVersion));
        assertEquals(HttpStatus.NOT_FOUND, versionRes.getStatusCode(), "타인 POST versions: " + versionRes.getBody());

        Resp deleteRes = delete(OTHER, "/api/v1/recipes/" + id);
        assertEquals(HttpStatus.NOT_FOUND, deleteRes.getStatusCode(), "타인 DELETE: " + deleteRes.getBody());

        // 소유자 데이터는 영향 없어야 한다
        assertEquals(HttpStatus.OK, get(OWNER, "/api/v1/recipes/" + id).getStatusCode());
    }

    // ---------- 케이스 6: B안 - 중량 없는 초안 허용, 확정에서 차단 ----------

    /** 중량 없는 STIR_FRY_GRILL 생성 본문 (초안). */
    private Map<String, Object> createBodyWithoutWeight(String title) {
        return Map.of(
                "title", title,
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "돼지고기를 볶는다")),
                "tags", List.of("통합테스트"));
    }

    @Test
    void case6_draftWithoutWeight_confirmBlockedUntilWeightFilled() throws Exception {
        String title = uniq("IT-CASE6-중량없는초안");
        // 1) 중량 없는 초안 생성 -> 201, DRAFT, draftVersion.mainWeightG는 null
        Resp created = post(OWNER, "/api/v1/recipes", createBodyWithoutWeight(title));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "중량 없는 초안 생성 실패: " + created.getBody());
        JsonNode body = json(created);
        assertEquals("DRAFT", body.get("status").asText());
        assertTrue(body.get("draftVersion").get("mainWeightG").isNull(),
                "draftVersion.mainWeightG가 null이 아님: " + body.get("draftVersion"));
        long id = body.get("id").asLong();

        // 2) 그 상태로 confirm -> 400 MAIN_WEIGHT_REQUIRED + details, 상태 전이 없음
        Resp blocked = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.BAD_REQUEST, blocked.getStatusCode(), "confirm 차단 실패: " + blocked.getBody());
        JsonNode err = json(blocked);
        assertEquals("MAIN_WEIGHT_REQUIRED", err.get("code").asText(), "에러 코드: " + err);
        assertNotNull(err.get("details"), "details 없음: " + err);
        assertTrue(err.get("details").has("mainWeightG"), "details.mainWeightG 없음: " + err);
        JsonNode still = detail(OWNER, id);
        assertEquals("DRAFT", still.get("status").asText(), "차단 후에도 DRAFT여야 함: " + still);
        assertEquals(0, still.get("currentVersionNo").asInt());

        // 3) 중량을 채운 뒤 confirm -> 200 READY (초안 내용 수정 API가 없어 테스트 DB에서 직접 채운다)
        int updated = jdbc.update(
                "UPDATE recipe_version SET main_weight_g = 300 WHERE recipe_id = ? AND version_no = 0", id);
        assertEquals(1, updated, "초안 중량 채우기 실패");
        Resp confirmed = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "중량 채운 뒤 confirm 실패: " + confirmed.getBody());
        JsonNode confirmedBody = json(confirmed);
        assertEquals("READY", confirmedBody.get("status").asText());
        assertEquals(1, confirmedBody.get("currentVersionNo").asInt());
    }

    // ---------- 케이스 5: 소프트 삭제 ----------

    @Test
    void case5_softDelete() throws Exception {
        String title = uniq("IT-CASE5-삭제대상");
        long id = createRecipe(OWNER, title);

        Resp deleteRes = delete(OWNER, "/api/v1/recipes/" + id);
        assertEquals(HttpStatus.NO_CONTENT, deleteRes.getStatusCode(), "DELETE: " + deleteRes.getBody());

        Resp getRes = get(OWNER, "/api/v1/recipes/" + id);
        assertEquals(HttpStatus.NOT_FOUND, getRes.getStatusCode(), "삭제 후 GET: " + getRes.getBody());

        java.net.URI listUri = org.springframework.web.util.UriComponentsBuilder
                .fromPath("/api/v1/recipes").queryParam("q", title).build().encode().toUri();
        Resp listRes = execute(MockMvcRequestBuilders.get(listUri)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + TestAuth.accessToken(mvc, om, OWNER)));
        assertEquals(HttpStatus.OK, listRes.getStatusCode(), "목록 조회 실패: " + listRes.getBody());
        JsonNode list = json(listRes);
        for (JsonNode item : list.get("content")) {
            assertFalse(item.get("id").asLong() == id, "삭제된 레시피가 목록에 남아 있음: " + item);
            assertFalse(title.equals(item.get("title").asText()), "삭제된 제목이 목록에 남아 있음: " + item);
        }
    }
}
