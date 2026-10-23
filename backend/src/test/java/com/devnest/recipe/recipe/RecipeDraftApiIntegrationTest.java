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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * PUT /recipes/{id}/draft (초안 버전 upsert) 통합 테스트.
 * 배경: start-structuring은 상태만 DRAFT로 바꾸고 초안 행을 만들지 않아,
 * URL 수집 레시피는 SC-09에서 저장할 방법이 없었다. 이 엔드포인트가 그 공백을 메운다.
 * 하네스는 RecipeApiIntegrationTest와 동일하다 (MockMvc + MariaDB 유닉스 소켓 + 실제 DB).
 * 시드: users 1=소유자, 2=타인 / ingredient 1=돼지고기, 2=설탕(TBSP 12g), 3=간장(TBSP 17g)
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
class RecipeDraftApiIntegrationTest {

    private static final long OWNER = 1L;
    private static final long OTHER = 2L;
    private static final long PORK = 1L;
    private static final long SUGAR = 2L;
    private static final long SOY = 3L;

    @Autowired
    private MockMvc mvc;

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

    private Resp put(long userId, String path, Object body) throws Exception {
        return execute(request(HttpMethod.PUT, path, userId, body));
    }

    private Resp patch(long userId, String path, Object body) throws Exception {
        return execute(request(HttpMethod.PATCH, path, userId, body));
    }

    private JsonNode detail(long userId, long id) throws Exception {
        Resp res = get(userId, "/api/v1/recipes/" + id);
        assertEquals(HttpStatus.OK, res.getStatusCode(), "상세 조회 실패: " + res.getBody());
        return json(res);
    }

    /** 표준 초안 본문: STIR_FRY_GRILL, mainWeightG=300, 인분 2, 재료 2개, 순서 2개. */
    private Map<String, Object> draftBody(int lockVersion) {
        return Map.of(
                "lockVersion", lockVersion,
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "mainWeightG", 300,
                "servingCount", 2,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(
                        Map.of("stepNo", 1, "content", "돼지고기를 볶는다"),
                        Map.of("stepNo", 2, "content", "설탕을 넣는다")));
    }

    /** POST /recipes 기본 생성 본문 (RecipeApiIntegrationTest와 동일 구성). */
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

    private long createRecipe(long userId, String title) throws Exception {
        Resp res = post(userId, "/api/v1/recipes", createBody(title));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "생성 실패: " + res.getBody());
        return json(res).get("id").asLong();
    }

    private static void assertDecimal(String expected, JsonNode node, String label) {
        assertNotNull(node, label + " 노드 없음");
        assertFalse(node.isNull(), label + "이 null");
        assertEquals(0, new BigDecimal(expected).compareTo(new BigDecimal(node.asText())),
                label + " 기대 " + expected + ", 실제 " + node.asText());
    }

    // ---------- 케이스 1: URL 수집 → 구조화 시작 → PUT draft → confirm ----------

    @Test
    void case1_urlCollected_putDraftThenConfirm() throws Exception {
        // 1) URL 저장 -> URL_ONLY, 버전 행 없음
        Resp saved = post(OWNER, "/api/v1/collections/url",
                Map.of("url", "https://example.com/" + uniq("r"), "title", uniq("IT-DRAFT1-수집레시피")));
        assertEquals(HttpStatus.CREATED, saved.getStatusCode(), "URL 저장 실패: " + saved.getBody());
        long id = json(saved).get("id").asLong();

        // 2) 구조화 시작 -> DRAFT (초안 행은 여전히 없어야 한다)
        Resp started = post(OWNER, "/api/v1/recipes/" + id + "/start-structuring", null);
        assertEquals(HttpStatus.OK, started.getStatusCode(), "구조화 시작 실패: " + started.getBody());
        assertEquals("DRAFT", json(started).get("status").asText());

        JsonNode before = detail(OWNER, id);
        assertEquals("DRAFT", before.get("status").asText());
        assertTrue(before.get("draftVersion").isNull(),
                "PUT 전에는 draftVersion이 null이어야 함: " + before.get("draftVersion"));
        int lockVersion = before.get("lockVersion").asInt();

        // 3) PUT draft -> 200, 초안이 생성되어 응답에 포함된다
        Resp put = put(OWNER, "/api/v1/recipes/" + id + "/draft", draftBody(lockVersion));
        assertEquals(HttpStatus.OK, put.getStatusCode(), "PUT draft 실패: " + put.getBody());
        JsonNode putBody = json(put);
        assertEquals("DRAFT", putBody.get("status").asText());
        JsonNode draft = putBody.get("draftVersion");
        assertNotNull(draft, "응답 draftVersion 없음: " + putBody);
        assertFalse(draft.isNull(), "응답 draftVersion이 null: " + putBody);
        assertEquals(0, draft.get("versionNo").asInt());
        assertEquals("STIR_FRY_GRILL", draft.get("category").asText());
        assertEquals("MAIN_100G", draft.get("denominatorType").asText());
        assertEquals(PORK, draft.get("mainIngredientId").asLong());
        assertDecimal("300", draft.get("mainWeightG"), "mainWeightG");
        assertDecimal("2", draft.get("servingCount"), "servingCount");
        assertEquals(2, draft.get("ingredients").size());
        assertEquals(2, draft.get("steps").size());
        assertEquals("설탕을 넣는다", draft.get("steps").get(1).get("content").asText());
        assertNotNull(putBody.get("unconvertibleIngredientIds"), "unconvertibleIngredientIds 없음: " + putBody);
        assertTrue(putBody.get("unconvertibleIngredientIds").isArray());

        // 4) GET 상세에서도 같은 초안이 보인다
        JsonNode detail = detail(OWNER, id);
        JsonNode detailDraft = detail.get("draftVersion");
        assertFalse(detailDraft.isNull(), "상세 draftVersion이 null: " + detail);
        assertEquals("STIR_FRY_GRILL", detailDraft.get("category").asText());
        assertEquals(2, detailDraft.get("ingredients").size());
        assertEquals(2, detailDraft.get("steps").size());

        // 5) confirm -> 200 READY
        Resp confirmed = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());
        JsonNode confirmedBody = json(confirmed);
        assertEquals("READY", confirmedBody.get("status").asText());
        assertEquals(1, confirmedBody.get("currentVersionNo").asInt());
        assertFalse(confirmedBody.get("currentVersion").isNull(), "currentVersion이 null: " + confirmedBody);
        assertEquals("STIR_FRY_GRILL", confirmedBody.get("currentVersion").get("category").asText());
    }

    // ---------- 케이스 2: 직접 만든 DRAFT에 PUT draft로 내용 교체 ----------

    @Test
    void case2_directDraft_putDraftReplacesContent() throws Exception {
        long id = createRecipe(OWNER, uniq("IT-DRAFT2-교체대상"));
        int lockVersion = detail(OWNER, id).get("lockVersion").asInt();

        // 1차 교체: 카테고리·주재료·재료·순서를 전부 다른 내용으로 (간장 1 TBSP, 순서 1개)
        Map<String, Object> replacement = Map.of(
                "lockVersion", lockVersion,
                "category", "SOUP_STEW",
                "mainIngredientId", SOY,
                "servingCount", 3,
                "ingredients", List.of(
                        Map.of("ingredientId", SOY, "quantity", 1, "unit", "TBSP",
                                "isMain", false, "sortOrder", 0)),
                "steps", List.of(Map.of("stepNo", 1, "content", "간장을 넣고 끓인다")));
        Resp put = put(OWNER, "/api/v1/recipes/" + id + "/draft", replacement);
        assertEquals(HttpStatus.OK, put.getStatusCode(), "PUT draft 교체 실패: " + put.getBody());

        JsonNode detail = detail(OWNER, id);
        JsonNode draft = detail.get("draftVersion");
        assertFalse(draft.isNull(), "draftVersion이 null: " + detail);
        assertEquals("SOUP_STEW", draft.get("category").asText());
        assertEquals(SOY, draft.get("mainIngredientId").asLong());
        assertTrue(draft.get("mainWeightG").isNull(), "교체 후 mainWeightG는 null이어야 함: " + draft);
        assertDecimal("3", draft.get("servingCount"), "servingCount");
        // 기존 재료 2개(돼지고기·설탕)가 남지 않고 새 재료 1개만 있어야 한다 (전체 교체)
        assertEquals(1, draft.get("ingredients").size(), "재료 전체 교체 실패: " + draft.get("ingredients"));
        assertEquals(SOY, draft.get("ingredients").get(0).get("ingredientId").asLong());
        assertDecimal("17", draft.get("ingredients").get(0).get("standardG"), "간장 standardG");
        assertEquals(1, draft.get("steps").size(), "순서 전체 교체 실패: " + draft.get("steps"));
        assertEquals("간장을 넣고 끓인다", draft.get("steps").get(0).get("content").asText());

        // 2차 교체: mainIngredientId를 생략(null)하면 주재료 연결이 비워져야 한다
        int lockVersion2 = detail.get("lockVersion").asInt();
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("lockVersion", lockVersion2);
        second.put("category", "STIR_FRY_GRILL");
        second.put("mainWeightG", 200);
        second.put("ingredients", List.of(
                Map.of("ingredientId", PORK, "quantity", 200, "unit", "G",
                        "isMain", true, "sortOrder", 0)));
        second.put("steps", List.of(Map.of("stepNo", 1, "content", "다시 볶는다")));
        Resp put2 = put(OWNER, "/api/v1/recipes/" + id + "/draft", second);
        assertEquals(HttpStatus.OK, put2.getStatusCode(), "PUT draft 2차 교체 실패: " + put2.getBody());

        JsonNode draft2 = detail(OWNER, id).get("draftVersion");
        assertEquals("STIR_FRY_GRILL", draft2.get("category").asText());
        assertTrue(draft2.get("mainIngredientId").isNull(),
                "mainIngredientId가 null로 비워지지 않음: " + draft2);
        assertDecimal("200", draft2.get("mainWeightG"), "mainWeightG");
        assertEquals(1, draft2.get("ingredients").size());
    }

    // ---------- 케이스 3: READY·URL_ONLY에 PUT draft -> 409 INVALID_STATE ----------

    @Test
    void case3_readyAndUrlOnly_putDraftReturns409() throws Exception {
        // READY
        long readyId = createRecipe(OWNER, uniq("IT-DRAFT3-확정됨"));
        Resp confirmed = post(OWNER, "/api/v1/recipes/" + readyId + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());
        int readyLock = detail(OWNER, readyId).get("lockVersion").asInt();

        Resp readyPut = put(OWNER, "/api/v1/recipes/" + readyId + "/draft", draftBody(readyLock));
        assertEquals(HttpStatus.CONFLICT, readyPut.getStatusCode(), "READY PUT: " + readyPut.getBody());
        JsonNode readyErr = json(readyPut);
        assertEquals("INVALID_STATE", readyErr.get("code").asText(), "에러 코드: " + readyErr);
        assertEquals("READY", readyErr.get("details").get("recipeStatus").asText(), "details: " + readyErr);

        // URL_ONLY (구조화 시작 전)
        Resp saved = post(OWNER, "/api/v1/collections/url",
                Map.of("url", "https://example.com/" + uniq("u"), "title", uniq("IT-DRAFT3-미구조화")));
        assertEquals(HttpStatus.CREATED, saved.getStatusCode(), "URL 저장 실패: " + saved.getBody());
        JsonNode savedBody = json(saved);
        long urlOnlyId = savedBody.get("id").asLong();
        int urlOnlyLock = savedBody.get("lockVersion").asInt();

        Resp urlPut = put(OWNER, "/api/v1/recipes/" + urlOnlyId + "/draft", draftBody(urlOnlyLock));
        assertEquals(HttpStatus.CONFLICT, urlPut.getStatusCode(), "URL_ONLY PUT: " + urlPut.getBody());
        JsonNode urlErr = json(urlPut);
        assertEquals("INVALID_STATE", urlErr.get("code").asText(), "에러 코드: " + urlErr);
        assertEquals("URL_ONLY", urlErr.get("details").get("recipeStatus").asText(), "details: " + urlErr);
    }

    // ---------- 케이스 4: 타인 레시피에 PUT draft -> 404 ----------

    @Test
    void case4_otherUser_putDraftReturns404() throws Exception {
        long id = createRecipe(OWNER, uniq("IT-DRAFT4-타인차단"));
        int lockVersion = detail(OWNER, id).get("lockVersion").asInt();

        Resp res = put(OTHER, "/api/v1/recipes/" + id + "/draft", draftBody(lockVersion));
        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode(), "타인 PUT draft: " + res.getBody());
        assertEquals("NOT_FOUND", json(res).get("code").asText());

        Resp missing = put(OWNER, "/api/v1/recipes/999999/draft", draftBody(lockVersion));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode(), "없는 레시피 PUT draft: " + missing.getBody());

        // 소유자 초안은 영향 없어야 한다
        JsonNode draft = detail(OWNER, id).get("draftVersion");
        assertFalse(draft.isNull());
        assertEquals(2, draft.get("ingredients").size());
    }

    // ---------- 케이스 5: 낡은 lockVersion -> 409, 누락 -> 400 ----------

    @Test
    void case5_staleLockVersion_putDraftReturns409() throws Exception {
        long id = createRecipe(OWNER, uniq("IT-DRAFT5-락충돌"));
        int staleLock = detail(OWNER, id).get("lockVersion").asInt();

        // PATCH로 레시피를 수정해 lockVersion을 전진시킨다
        Resp patched = patch(OWNER, "/api/v1/recipes/" + id,
                Map.<String, Object>of("title", uniq("IT-DRAFT5-수정됨"), "lockVersion", staleLock));
        assertEquals(HttpStatus.OK, patched.getStatusCode(), "PATCH 실패: " + patched.getBody());

        Resp stale = put(OWNER, "/api/v1/recipes/" + id + "/draft", draftBody(staleLock));
        assertEquals(HttpStatus.CONFLICT, stale.getStatusCode(), "낡은 lockVersion PUT: " + stale.getBody());
        assertEquals("VERSION_CONFLICT", json(stale).get("code").asText());

        // lockVersion 누락 -> 400 VALIDATION_FAILED
        Map<String, Object> noLock = new LinkedHashMap<>(draftBody(staleLock));
        noLock.remove("lockVersion");
        Resp missing = put(OWNER, "/api/v1/recipes/" + id + "/draft", noLock);
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode(), "lockVersion 누락 PUT: " + missing.getBody());
        assertEquals("VALIDATION_FAILED", json(missing).get("code").asText());

        // 현재 lockVersion으로는 정상 저장된다
        int currentLock = detail(OWNER, id).get("lockVersion").asInt();
        Resp ok = put(OWNER, "/api/v1/recipes/" + id + "/draft", draftBody(currentLock));
        assertEquals(HttpStatus.OK, ok.getStatusCode(), "현재 lockVersion PUT 실패: " + ok.getBody());
    }

    // ---------- 케이스 6: 중량 없는 STIR_FRY_GRILL 초안 - PUT은 성공, confirm은 차단 ----------

    @Test
    void case6_noWeightDraft_putOkButConfirmBlocked() throws Exception {
        // 중량 없는 초안 생성 (POST /recipes도 B안으로 허용)
        Map<String, Object> createNoWeight = Map.of(
                "title", uniq("IT-DRAFT6-중량없음"),
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "돼지고기를 볶는다")));
        Resp created = post(OWNER, "/api/v1/recipes", createNoWeight);
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "중량 없는 생성 실패: " + created.getBody());
        long id = json(created).get("id").asLong();
        int lockVersion = detail(OWNER, id).get("lockVersion").asInt();

        // PUT draft (mainWeightG 없음, 설탕 2->3 TBSP로 교체) -> 200이어야 한다
        Map<String, Object> noWeightDraft = Map.of(
                "lockVersion", lockVersion,
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 3, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "돼지고기를 볶는다")));
        Resp put = put(OWNER, "/api/v1/recipes/" + id + "/draft", noWeightDraft);
        assertEquals(HttpStatus.OK, put.getStatusCode(), "중량 없는 PUT draft 실패: " + put.getBody());
        JsonNode draft = json(put).get("draftVersion");
        assertTrue(draft.get("mainWeightG").isNull(), "mainWeightG가 null이 아님: " + draft);
        // 교체가 실제 반영됐는지: 설탕 standardG 3 TBSP x 12g = 36
        JsonNode sugar = null;
        for (JsonNode ing : draft.get("ingredients")) {
            if (ing.get("ingredientId").asLong() == SUGAR) {
                sugar = ing;
            }
        }
        assertNotNull(sugar, "설탕 재료 없음: " + draft);
        assertDecimal("36", sugar.get("standardG"), "설탕 standardG");

        // confirm -> 400 MAIN_WEIGHT_REQUIRED, 상태는 DRAFT 유지
        Resp blocked = post(OWNER, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.BAD_REQUEST, blocked.getStatusCode(), "confirm 차단 실패: " + blocked.getBody());
        JsonNode err = json(blocked);
        assertEquals("MAIN_WEIGHT_REQUIRED", err.get("code").asText(), "에러 코드: " + err);
        assertEquals("DRAFT", detail(OWNER, id).get("status").asText());
    }
}
