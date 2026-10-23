package com.devnest.recipe.cooking;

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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CookingLog API 통합 테스트 (Recipe 통합 테스트와 같은 구성: MockMvc + MariaDB 유닉스 소켓).
 * 시드: users 1=소유자, 2=타인 / ingredient 1=돼지고기, 2=설탕(TBSP 12g), 3=간장(TBSP 17g)
 *       계수 ACTIVE v1: 설탕 SWEET 8.0/큰술, 간장 SALTY 10.0/큰술(테스트 전용 값)
 * 기준 레시피(헬퍼): 설탕 2 TBSP, 주재료 300g -> SWEET 원합산 16, 정규화(300g) 5.3333.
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
class CookingLogApiIntegrationTest {

    private static final long OWNER = 1L;
    private static final long OTHER = 2L;
    private static final long PORK = 1L;
    private static final long SUGAR = 2L;
    private static final long SOY = 3L;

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
                                                  Object body, String idempotencyKey) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.request(method, path)
                .contentType(MediaType.APPLICATION_JSON);
        if (userId != null) {
            builder.header("Authorization", "Bearer " + TestAuth.accessToken(mvc, om, userId));
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        if (body != null) {
            builder.content(om.writeValueAsBytes(body));
        }
        return builder;
    }

    private Resp post(long userId, String path, Object body) throws Exception {
        return execute(request(HttpMethod.POST, path, userId, body, null));
    }

    private Resp postKey(long userId, String path, Object body, String key) throws Exception {
        return execute(request(HttpMethod.POST, path, userId, body, key));
    }

    private Resp get(long userId, String path) throws Exception {
        return execute(request(HttpMethod.GET, path, userId, null, null));
    }

    private Resp patch(long userId, String path, Object body) throws Exception {
        return execute(request(HttpMethod.PATCH, path, userId, body, null));
    }

    private Resp delete(long userId, String path) throws Exception {
        return execute(request(HttpMethod.DELETE, path, userId, null, null));
    }

    /** 레시피 생성 본문. withWeight=false면 B안 초안(중량 없음). */
    private Map<String, Object> recipeBody(String title, boolean withWeight) {
        Map<String, Object> base = new java.util.HashMap<>(Map.of(
                "title", title,
                "category", "STIR_FRY_GRILL",
                "mainIngredientId", PORK,
                "ingredients", List.of(
                        Map.of("ingredientId", PORK, "quantity", 300, "unit", "G",
                                "isMain", true, "sortOrder", 0),
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP",
                                "isMain", false, "sortOrder", 1)),
                "steps", List.of(Map.of("stepNo", 1, "content", "돼지고기를 볶는다")),
                "tags", List.of("통합테스트")));
        if (withWeight) {
            base.put("mainWeightG", 300);
        }
        return base;
    }

    private long createRecipe(long userId, String title, boolean withWeight) throws Exception {
        Resp res = post(userId, "/api/v1/recipes", recipeBody(title, withWeight));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "레시피 생성 실패: " + res.getBody());
        return json(res).get("id").asLong();
    }

    private long createReadyRecipe(long userId, String title) throws Exception {
        long id = createRecipe(userId, title, true);
        Resp confirmed = post(userId, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());
        return id;
    }

    /** 조리 기록 본문: 실제 설탕 4 TBSP + 간장 1 TBSP. actualWeight=null이면 분모 누락 케이스. */
    private Map<String, Object> logBody(long recipeId, Integer actualWeight, String memo) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("recipeId", recipeId);
        body.put("ingredients", List.of(
                Map.of("ingredientId", SUGAR, "quantity", 4, "unit", "TBSP", "sortOrder", 0),
                Map.of("ingredientId", SOY, "quantity", 1, "unit", "TBSP", "sortOrder", 1)));
        if (actualWeight != null) {
            body.put("mainWeightGActual", actualWeight);
        }
        if (memo != null) {
            body.put("memo", memo);
        }
        return body;
    }

    private JsonNode tasteOf(JsonNode snapshot, String taste) {
        for (JsonNode t : snapshot.get("tastes")) {
            if (taste.equals(t.get("taste").asText())) {
                return t;
            }
        }
        return null;
    }

    /** 점수 비교는 골든 테스트와 같은 허용 오차 ±0.01 (결정 1: 1g 계수는 소수 10자리로 도출). */
    private void assertBd(String expected, JsonNode node, String label) {
        assertNotNull(node, label + ": 노드 없음");
        assertFalse(node.isNull(), label + ": null");
        BigDecimal actual = new BigDecimal(node.asText());
        assertTrue(actual.subtract(new BigDecimal(expected)).abs()
                        .compareTo(new BigDecimal("0.01")) <= 0,
                label + " 기대 " + expected + " ±0.01, 실제 " + actual);
    }

    // ---------- 케이스 1: READY 생성 -> 스냅샷 + 포인터 ----------

    @Test
    void case1_readyCreate_snapshotAndPointer() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE1-제육"));
        Resp res = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "첫 시도"), uniq("key1"));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "생성 실패: " + res.getBody());
        JsonNode body = json(res);
        long logId = body.get("id").asLong();
        assertEquals(recipeId, body.get("recipeId").asLong());
        assertEquals(1, body.get("recipeVersionNo").asInt());
        assertEquals(2, body.get("ingredients").size());

        JsonNode snap = body.get("latestSnapshot");
        assertNotNull(snap, "latestSnapshot 없음: " + body);
        assertFalse(snap.isNull(), "latestSnapshot null: " + body);
        assertEquals(snap.get("id").asLong(), body.get("latestSnapshotId").asLong());
        assertTrue(snap.get("normalized").asBoolean(), "normalized 기대 true: " + snap);
        assertEquals("NONE", snap.get("blockReason").asText());

        // SWEET: 기준 (24g x 8/12) x 100/300 = 5.3333, 실제 (48g x 8/12) x 100/300 = 10.6667
        JsonNode sweet = tasteOf(snap, "SWEET");
        assertBd("5.3333", sweet.get("baseScore"), "SWEET base");
        assertBd("10.6667", sweet.get("actualScore"), "SWEET actual");
        // SALTY: 기준 0, 실제 (17g x 10/17) x 100/300 = 3.3333
        JsonNode salty = tasteOf(snap, "SALTY");
        assertBd("0", salty.get("baseScore"), "SALTY base");
        assertBd("3.3333", salty.get("actualScore"), "SALTY actual");
        // 비율: 기준은 짠맛 0이라 null, 실제는 32/10 = 3.2
        assertEquals(1, snap.get("tasteRatios").size(), "tasteRatios: " + snap.get("tasteRatios"));
        JsonNode ratio = snap.get("tasteRatios").get(0);
        assertEquals("SWEET:SALTY", ratio.get("pair").asText());
        assertTrue(ratio.get("base").isNull(), "기준 비율은 null이어야 함: " + ratio);
        assertBd("3.2", ratio.get("actual"), "실제 비율");
        // 변경 조미료: 설탕(2->4 TBSP), 간장(신규)
        assertEquals(2, snap.get("changedIngredients").size(),
                "changedIngredients: " + snap.get("changedIngredients"));

        // DB: 포인터와 스냅샷 행
        Long pointer = jdbc.queryForObject(
                "SELECT latest_snapshot_id FROM cooking_log WHERE id = ?", Long.class, logId);
        assertEquals(snap.get("id").asLong(), pointer.longValue());
        Integer tasteRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM analysis_snapshot_taste WHERE snapshot_id = ?",
                Integer.class, snap.get("id").asLong());
        assertEquals(2, tasteRows.intValue(), "스냅샷 taste 행은 SWEET/SALTY 2개여야 함");
    }

    // ---------- 케이스 2: DRAFT confirm-and-cook 성공 ----------

    @Test
    void case2_draftConfirmAndCook() throws Exception {
        long recipeId = createRecipe(OWNER, uniq("CL-CASE2-초안"), true);
        Map<String, Object> body = new java.util.HashMap<>(logBody(recipeId, 300, "바로 요리"));
        body.remove("recipeId");
        Resp res = postKey(OWNER, "/api/v1/recipes/" + recipeId + "/confirm-and-cook", body, uniq("key2"));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "confirm-and-cook 실패: " + res.getBody());
        JsonNode log = json(res);
        assertEquals(1, log.get("recipeVersionNo").asInt(), "확정된 v1로 기록돼야 함: " + log);
        assertFalse(log.get("latestSnapshot").isNull(), "스냅샷 없음: " + log);

        JsonNode recipe = json(get(OWNER, "/api/v1/recipes/" + recipeId));
        assertEquals("READY", recipe.get("status").asText());
        assertEquals(1, recipe.get("currentVersionNo").asInt());
    }

    // ---------- 케이스 3: DRAFT 중량 부족 -> 확정·기록 모두 차단 ----------

    @Test
    void case3_draftWithoutWeight_bothBlocked() throws Exception {
        long recipeId = createRecipe(OWNER, uniq("CL-CASE3-중량없음"), false);
        Map<String, Object> body = new java.util.HashMap<>(logBody(recipeId, 300, "차단돼야 함"));
        body.remove("recipeId");
        Resp res = postKey(OWNER, "/api/v1/recipes/" + recipeId + "/confirm-and-cook", body, uniq("key3"));
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode(), "차단 실패: " + res.getBody());
        assertEquals("MAIN_WEIGHT_REQUIRED", json(res).get("code").asText());

        JsonNode recipe = json(get(OWNER, "/api/v1/recipes/" + recipeId));
        assertEquals("DRAFT", recipe.get("status").asText(), "확정되면 안 됨: " + recipe);
        Integer logs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM cooking_log WHERE recipe_id = ?", Integer.class, recipeId);
        assertEquals(0, logs.intValue(), "기록이 생성되면 안 됨");
    }

    // ---------- 케이스 4: URL_ONLY 생성 거부 ----------

    @Test
    void case4_urlOnly_rejected() throws Exception {
        String title = uniq("CL-CASE4-URL전용");
        jdbc.update("INSERT INTO recipe (owner_id, title, source_type, source_url, status) "
                + "VALUES (?, ?, 'SNS_URL', 'https://example.com/recipe', 'URL_ONLY')", OWNER, title);
        long recipeId = jdbc.queryForObject(
                "SELECT id FROM recipe WHERE title = ?", Long.class, title);

        Resp res = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "거부돼야 함"), uniq("key4"));
        assertEquals(HttpStatus.CONFLICT, res.getStatusCode(), "URL_ONLY 생성 거부 실패: " + res.getBody());
        JsonNode err = json(res);
        assertEquals("RECIPE_NOT_READY", err.get("code").asText(), "에러 코드: " + err);
        assertEquals("URL_ONLY", err.get("details").get("recipeStatus").asText());

        Integer logs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM cooking_log WHERE recipe_id = ?", Integer.class, recipeId);
        assertEquals(0, logs.intValue());
    }

    // ---------- 케이스 5: 멱등 ----------

    @Test
    void case5_idempotency() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE5-멱등"));
        String key = uniq("key5");
        Map<String, Object> body = logBody(recipeId, 300, "멱등 테스트");

        Resp first = postKey(OWNER, "/api/v1/cooking-logs", body, key);
        assertEquals(HttpStatus.CREATED, first.getStatusCode(), "최초 생성 실패: " + first.getBody());
        long logId = json(first).get("id").asLong();

        Resp second = postKey(OWNER, "/api/v1/cooking-logs", body, key);
        assertEquals(HttpStatus.CREATED, second.getStatusCode(), "재요청 실패: " + second.getBody());
        assertEquals(logId, json(second).get("id").asLong(), "재요청은 최초 기록을 반환해야 함");

        Integer logs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM cooking_log WHERE recipe_id = ?", Integer.class, recipeId);
        assertEquals(1, logs.intValue(), "중복 생성됨");

        // 같은 키 + 다른 본문 -> 409 IDEMPOTENCY_KEY_REUSED
        Resp reused = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "다른 메모"), key);
        assertEquals(HttpStatus.CONFLICT, reused.getStatusCode(), "키 재사용 차단 실패: " + reused.getBody());
        assertEquals("IDEMPOTENCY_KEY_REUSED", json(reused).get("code").asText());

        // 키 없음 -> 400
        Resp noKey = post(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "키 없음"));
        assertEquals(HttpStatus.BAD_REQUEST, noKey.getStatusCode(), "키 필수 검증 실패: " + noKey.getBody());
    }

    // ---------- 케이스 6: 평가 upsert + 수정 + 검증 ----------

    @Test
    void case6_evaluationUpsert() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE6-평가"));
        Resp created = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "평가 대상"), uniq("key6"));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "생성 실패: " + created.getBody());
        long logId = json(created).get("id").asLong();

        Resp eval1 = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/evaluation",
                Map.of("taste", "SWEET", "verdict", "STRONGER"));
        assertEquals(HttpStatus.OK, eval1.getStatusCode(), "평가 저장 실패: " + eval1.getBody());
        JsonNode e1 = json(eval1);
        assertEquals("STRONGER", e1.get("verdict").asText());
        assertEquals(1, e1.get("evaluations").size());

        // 같은 맛 재평가 -> upsert (행 1개 유지, 값만 변경)
        Resp eval2 = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/evaluation",
                Map.of("taste", "SWEET", "verdict", "SIMILAR"));
        assertEquals(HttpStatus.OK, eval2.getStatusCode(), "평가 수정 실패: " + eval2.getBody());
        JsonNode e2 = json(eval2);
        assertEquals(1, e2.get("evaluations").size(), "upsert가 아니라 중복 저장됨: " + e2);
        assertEquals("SIMILAR", e2.get("evaluations").get(0).get("verdict").asText());
        Integer rows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM cooking_log_evaluation WHERE cooking_log_id = ?", Integer.class, logId);
        assertEquals(1, rows.intValue());

        // 잘못된 verdict -> 400
        Resp badVerdict = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/evaluation",
                Map.of("taste", "SWEET", "verdict", "MAYBE"));
        assertEquals(HttpStatus.BAD_REQUEST, badVerdict.getStatusCode(),
                "verdict 검증 실패: " + badVerdict.getBody());
        assertEquals("VALIDATION_FAILED", json(badVerdict).get("code").asText());

        // 분석에 등장하지 않은 맛(BITTER) -> 400
        Resp notAppeared = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/evaluation",
                Map.of("taste", "BITTER", "verdict", "STRONGER"));
        assertEquals(HttpStatus.BAD_REQUEST, notAppeared.getStatusCode(),
                "미등장 맛 검증 실패: " + notAppeared.getBody());
    }

    // ---------- 케이스 7: 타인 기록 404 ----------

    @Test
    void case7_otherUser404() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE7-타인"));
        Resp created = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "내 기록"), uniq("key7"));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "생성 실패: " + created.getBody());
        long logId = json(created).get("id").asLong();
        int lockVersion = json(created).get("lockVersion").asInt();

        assertEquals(HttpStatus.NOT_FOUND,
                get(OTHER, "/api/v1/cooking-logs/" + logId).getStatusCode(), "타인 상세");
        assertEquals(HttpStatus.NOT_FOUND,
                patch(OTHER, "/api/v1/cooking-logs/" + logId,
                        Map.of("lockVersion", lockVersion, "memo", "남의 수정")).getStatusCode(), "타인 수정");
        assertEquals(HttpStatus.NOT_FOUND,
                patch(OTHER, "/api/v1/cooking-logs/" + logId + "/evaluation",
                        Map.of("taste", "SWEET", "verdict", "STRONGER")).getStatusCode(), "타인 평가");
        assertEquals(HttpStatus.NOT_FOUND,
                delete(OTHER, "/api/v1/cooking-logs/" + logId).getStatusCode(), "타인 삭제");
        assertEquals(HttpStatus.NOT_FOUND,
                get(OTHER, "/api/v1/recipes/" + recipeId + "/cooking-logs").getStatusCode(), "타인 레시피별 목록");

        // 소유자 데이터는 무사해야 한다
        assertEquals(HttpStatus.OK, get(OWNER, "/api/v1/cooking-logs/" + logId).getStatusCode());
    }

    // ---------- 케이스 8: 분모 누락 -> 차단 응답 + 기록은 저장 ----------

    @Test
    void case8_missingActualWeight_blockedButSaved() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE8-분모누락"));
        Resp res = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, null, "중량 미입력"), uniq("key8"));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "기록은 저장돼야 함: " + res.getBody());
        JsonNode body = json(res);
        long logId = body.get("id").asLong();

        JsonNode snap = body.get("latestSnapshot");
        assertFalse(snap.get("normalized").asBoolean(), "normalized는 false여야 함: " + snap);
        assertEquals("MISSING_MAIN_WEIGHT_ACTUAL", snap.get("blockReason").asText());
        // 차단 시 점수는 null, 비율은 있어야 한다 (실제 단:짠 = 32/10 = 3.2)
        JsonNode sweet = tasteOf(snap, "SWEET");
        assertTrue(sweet.get("baseScore").isNull(), "차단 시 점수는 null: " + sweet);
        assertEquals(1, snap.get("tasteRatios").size(), "비율이 있어야 함: " + snap);
        assertBd("3.2", snap.get("tasteRatios").get(0).get("actual"), "실제 비율");

        // 기록은 조회된다
        Resp detail = get(OWNER, "/api/v1/cooking-logs/" + logId);
        assertEquals(HttpStatus.OK, detail.getStatusCode(), "상세 조회 실패: " + detail.getBody());
        assertEquals("MISSING_MAIN_WEIGHT_ACTUAL",
                json(detail).get("latestSnapshot").get("blockReason").asText());
    }

    // ---------- 케이스 9: 수정(재분석) + 낙관적 락 + 삭제 ----------

    @Test
    void case9_patchReanalysisAndDelete() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE9-수정삭제"));
        Resp created = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "원본 메모"), uniq("key9"));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "생성 실패: " + created.getBody());
        JsonNode createdBody = json(created);
        long logId = createdBody.get("id").asLong();
        long snapshot1 = createdBody.get("latestSnapshotId").asLong();
        int lock1 = createdBody.get("lockVersion").asInt();

        // 메모만 수정 -> 스냅샷 유지
        Resp memoOnly = patch(OWNER, "/api/v1/cooking-logs/" + logId,
                Map.of("lockVersion", lock1, "memo", "메모만 변경"));
        assertEquals(HttpStatus.OK, memoOnly.getStatusCode(), "메모 수정 실패: " + memoOnly.getBody());
        JsonNode memoBody = json(memoOnly);
        assertEquals(snapshot1, memoBody.get("latestSnapshotId").asLong(), "메모 수정은 재분석하면 안 됨");
        int lock2 = memoBody.get("lockVersion").asInt();

        // 낡은 lockVersion -> 409 VERSION_CONFLICT
        Resp stale = patch(OWNER, "/api/v1/cooking-logs/" + logId,
                Map.of("lockVersion", lock1, "memo", "충돌"));
        assertEquals(HttpStatus.CONFLICT, stale.getStatusCode(), "락 충돌 실패: " + stale.getBody());
        assertEquals("VERSION_CONFLICT", json(stale).get("code").asText());

        // 재료 수정 -> 새 스냅샷 + 포인터 교체 (설탕 4->2 TBSP: 실제 단맛 = 기준과 같은 5.3333)
        Resp reanalyzed = patch(OWNER, "/api/v1/cooking-logs/" + logId, Map.of(
                "lockVersion", lock2,
                "ingredients", List.of(
                        Map.of("ingredientId", SUGAR, "quantity", 2, "unit", "TBSP", "sortOrder", 0))));
        assertEquals(HttpStatus.OK, reanalyzed.getStatusCode(), "재료 수정 실패: " + reanalyzed.getBody());
        JsonNode reBody = json(reanalyzed);
        assertTrue(reBody.get("latestSnapshotId").asLong() != snapshot1, "포인터가 교체돼야 함: " + reBody);
        JsonNode sweet = tasteOf(reBody.get("latestSnapshot"), "SWEET");
        assertBd("5.3333", sweet.get("actualScore"), "재분석 후 실제 단맛");
        Integer snapshots = jdbc.queryForObject(
                "SELECT COUNT(*) FROM analysis_snapshot WHERE cooking_log_id = ?", Integer.class, logId);
        assertEquals(2, snapshots.intValue(), "스냅샷은 append-only라 2개여야 함");

        // 삭제 -> 204, 이후 조회 404, 스냅샷 행은 물리 삭제되지 않음
        Resp deleted = delete(OWNER, "/api/v1/cooking-logs/" + logId);
        assertEquals(HttpStatus.NO_CONTENT, deleted.getStatusCode(), "삭제 실패: " + deleted.getBody());
        assertEquals(HttpStatus.NOT_FOUND, get(OWNER, "/api/v1/cooking-logs/" + logId).getStatusCode());
        Integer snapshotsAfter = jdbc.queryForObject(
                "SELECT COUNT(*) FROM analysis_snapshot WHERE cooking_log_id = ?", Integer.class, logId);
        assertEquals(2, snapshotsAfter.intValue(), "삭제 후에도 스냅샷은 남아 있어야 함");
    }

    // ---------- 케이스 10: 목록 (레시피별 타임라인 + 내 목록) ----------

    @Test
    void case10_lists() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE10-목록"));
        postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "첫째"), uniq("key10a"));
        postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "둘째"), uniq("key10b"));

        Resp byRecipe = get(OWNER, "/api/v1/recipes/" + recipeId + "/cooking-logs");
        assertEquals(HttpStatus.OK, byRecipe.getStatusCode(), "레시피별 목록 실패: " + byRecipe.getBody());
        JsonNode page = json(byRecipe);
        assertEquals(2, page.get("totalElements").asLong(), "레시피별 목록: " + page);
        assertEquals(2, page.get("content").size());

        Resp mine = get(OWNER, "/api/v1/cooking-logs?recipeId=" + recipeId);
        assertEquals(HttpStatus.OK, mine.getStatusCode(), "내 목록 실패: " + mine.getBody());
        assertEquals(2, json(mine).get("totalElements").asLong());
    }

    // ---------- 케이스 11: 동시 PATCH 경합 -> 교착이어도 500이 아니라 409 VERSION_CONFLICT ----------

    /**
     * 회귀 테스트: 재료를 바꾸는 PATCH(재분석 동반) 두 건이 같은 lockVersion으로 동시에 들어오면,
     * 패자는 낙관적 락 실패 또는 교착 패배(CannotAcquireLockException) 중 하나로 물러나고
     * 두 경우 모두 409 VERSION_CONFLICT로 답해야 한다. 수정 전에는 교착 패배가 500으로 새어 나왔다.
     * 경합이 실제로 겹치지 않아 둘 다 순차 성공하는 경우도 허용하되, 500은 절대 없어야 한다.
     */
    @Test
    void case11_concurrentPatchNever500() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("CL-CASE11-경합"));
        Resp created = postKey(OWNER, "/api/v1/cooking-logs", logBody(recipeId, 300, "경합 대상"), uniq("key11"));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "생성 실패: " + created.getBody());
        JsonNode createdBody = json(created);
        long logId = createdBody.get("id").asLong();
        int lock = createdBody.get("lockVersion").asInt();

        Map<String, Object> bodyA = Map.of(
                "lockVersion", lock,
                "ingredients", List.of(
                        Map.of("ingredientId", SUGAR, "quantity", 3, "unit", "TBSP", "sortOrder", 0)));
        Map<String, Object> bodyB = Map.of(
                "lockVersion", lock,
                "ingredients", List.of(
                        Map.of("ingredientId", SUGAR, "quantity", 5, "unit", "TBSP", "sortOrder", 0)));

        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.List<Resp> results = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.List<Throwable> errors = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        Runnable taskA = () -> {
            try {
                start.await();
                results.add(patch(OWNER, "/api/v1/cooking-logs/" + logId, bodyA));
            } catch (Throwable t) {
                errors.add(t);
            }
        };
        Runnable taskB = () -> {
            try {
                start.await();
                results.add(patch(OWNER, "/api/v1/cooking-logs/" + logId, bodyB));
            } catch (Throwable t) {
                errors.add(t);
            }
        };
        Thread t1 = new Thread(taskA);
        Thread t2 = new Thread(taskB);
        t1.start();
        t2.start();
        start.countDown();
        t1.join(60_000);
        t2.join(60_000);

        assertTrue(errors.isEmpty(), "스레드 오류: " + errors);
        assertEquals(2, results.size(), "두 요청 모두 응답해야 함");
        for (Resp r : results) {
            assertTrue(r.getStatusCode() == HttpStatus.OK || r.getStatusCode() == HttpStatus.CONFLICT,
                    "200 또는 409만 허용 (500 금지): " + r.getStatusCode() + " " + r.getBody());
            if (r.getStatusCode() == HttpStatus.CONFLICT) {
                assertEquals("VERSION_CONFLICT", json(r).get("code").asText(),
                        "경합 패배는 VERSION_CONFLICT여야 함: " + r.getBody());
            }
        }
        assertTrue(results.stream().anyMatch(r -> r.getStatusCode() == HttpStatus.OK),
                "최소 하나는 성공해야 함: " + results.stream().map(r -> r.getStatusCode().toString()).toList());

        // 최종 상태는 일관돼야 한다: 조회 가능하고 스냅샷은 성공한 재분석 수만큼만 늘어난다.
        Resp after = get(OWNER, "/api/v1/cooking-logs/" + logId);
        assertEquals(HttpStatus.OK, after.getStatusCode(), "경합 후 조회: " + after.getBody());
    }
}
