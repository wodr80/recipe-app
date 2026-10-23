package com.devnest.recipe.taste;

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
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TasteAnalysis API 통합 테스트 (기존 통합 테스트와 같은 구성: MockMvc + MariaDB 유닉스 소켓).
 * 시드 계수 ACTIVE v1: 설탕 SWEET 8.0/큰술(12g), 간장 SALTY 10.0/큰술(17g).
 * 기준 레시피: 설탕 2 TBSP·주재료 300g / 실제: 설탕 4 TBSP·간장 1 TBSP·실제 중량 300g.
 *   SWEET 정규화: 기준 5.3333, 실제 10.6667 / SALTY 정규화: 기준 0, 실제 3.3333.
 * 분석 조회 응답은 결정 1 표시 규칙으로 소수 1자리 반올림된다 (5.3 / 10.7 / 3.3).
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
class TasteAnalysisApiIntegrationTest {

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

    private Map<String, Object> recipeBody(String title) {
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

    private long createReadyRecipe(long userId, String title) throws Exception {
        Resp created = post(userId, "/api/v1/recipes", recipeBody(title));
        assertEquals(HttpStatus.CREATED, created.getStatusCode(), "레시피 생성 실패: " + created.getBody());
        long id = json(created).get("id").asLong();
        Resp confirmed = post(userId, "/api/v1/recipes/" + id + "/confirm", null);
        assertEquals(HttpStatus.OK, confirmed.getStatusCode(), "confirm 실패: " + confirmed.getBody());
        return id;
    }

    /** 조리 기록 본문: 실제 설탕 4 TBSP + 간장 1 TBSP. actualWeight=null이면 분모 누락. */
    private Map<String, Object> logBody(long recipeId, Integer actualWeight) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("recipeId", recipeId);
        body.put("ingredients", List.of(
                Map.of("ingredientId", SUGAR, "quantity", 4, "unit", "TBSP", "sortOrder", 0),
                Map.of("ingredientId", SOY, "quantity", 1, "unit", "TBSP", "sortOrder", 1)));
        if (actualWeight != null) {
            body.put("mainWeightGActual", actualWeight);
        }
        return body;
    }

    private JsonNode createLog(long userId, long recipeId, Integer actualWeight) throws Exception {
        Resp res = postKey(userId, "/api/v1/cooking-logs", logBody(recipeId, actualWeight), uniq("key"));
        assertEquals(HttpStatus.CREATED, res.getStatusCode(), "기록 생성 실패: " + res.getBody());
        return json(res);
    }

    private JsonNode tasteOf(JsonNode analysis, String taste) {
        for (JsonNode t : analysis.get("tastes")) {
            if (taste.equals(t.get("taste").asText())) {
                return t;
            }
        }
        return null;
    }

    /** 표시값(소수 1자리) 동등 비교. */
    private void assertDisplay(String expected, JsonNode node, String label) {
        assertNotNull(node, label + ": 노드 없음");
        assertFalse(node.isNull(), label + ": null");
        BigDecimal actual = new BigDecimal(node.asText());
        assertEquals(0, actual.compareTo(new BigDecimal(expected)),
                label + " 기대 " + expected + ", 실제 " + actual);
    }

    /** 분석 조회의 표시값이 생성 응답의 원 정밀도 값을 1자리로 반올림한 것과 같은지. */
    private void assertRoundedEquals(JsonNode rawValue, JsonNode displayValue, String label) {
        BigDecimal rounded = new BigDecimal(rawValue.asText()).setScale(1, RoundingMode.HALF_UP);
        BigDecimal display = new BigDecimal(displayValue.asText());
        assertEquals(0, rounded.compareTo(display),
                label + " 반올림 기대 " + rounded + ", 실제 " + display);
    }

    // ---------- 케이스 1: 분석 조회가 생성 시 스냅샷과 일치 ----------

    @Test
    void case1_analysisMatchesCreationSnapshot() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("TA-CASE1-조회일치"));
        JsonNode created = createLog(OWNER, recipeId, 300);
        long logId = created.get("id").asLong();
        JsonNode createdSnap = created.get("latestSnapshot");

        Resp res = get(OWNER, "/api/v1/cooking-logs/" + logId + "/analysis");
        assertEquals(HttpStatus.OK, res.getStatusCode(), "분석 조회 실패: " + res.getBody());
        JsonNode a = json(res);
        assertEquals(createdSnap.get("id").asLong(), a.get("snapshotId").asLong());
        assertTrue(a.get("latest").asBoolean());
        assertTrue(a.get("normalized").asBoolean());
        assertEquals("NONE", a.get("blockReason").asText());
        assertEquals(createdSnap.get("coefficientSetVersion").asInt(), a.get("coefficientSetVersion").asInt());
        assertEquals(createdSnap.get("conversionVersion").asInt(), a.get("conversionVersion").asInt());
        assertEquals(createdSnap.get("formulaVersion").asText(), a.get("formulaVersion").asText());

        // 점수는 생성 응답(원 정밀도)을 소수 1자리로 반올림한 표시값이어야 한다
        JsonNode sweetCreated = null;
        JsonNode saltyCreated = null;
        for (JsonNode t : createdSnap.get("tastes")) {
            if ("SWEET".equals(t.get("taste").asText())) sweetCreated = t;
            if ("SALTY".equals(t.get("taste").asText())) saltyCreated = t;
        }
        JsonNode sweet = tasteOf(a, "SWEET");
        assertRoundedEquals(sweetCreated.get("baseScore"), sweet.get("baseScore"), "SWEET base");
        assertRoundedEquals(sweetCreated.get("actualScore"), sweet.get("actualScore"), "SWEET actual");
        assertDisplay("5.3", sweet.get("baseScore"), "SWEET base 표시");
        assertDisplay("10.7", sweet.get("actualScore"), "SWEET actual 표시");
        // 증감률: (10.6667-5.3333)/5.3333 -> +100% (정수)
        assertEquals(100, sweet.get("changeRatePercent").asInt(), "SWEET 증감률: " + sweet);
        assertEquals("RATE", sweet.get("notation").asText());
        assertEquals("+100%", sweet.get("display").asText());

        // 기준 0인 맛(SALTY): 증감률 대신 '없던 맛 추가됨' 표기
        JsonNode salty = tasteOf(a, "SALTY");
        assertDisplay("0.0", salty.get("baseScore"), "SALTY base 표시");
        assertDisplay("3.3", salty.get("actualScore"), "SALTY actual 표시");
        assertTrue(salty.get("changeRatePercent").isNull(), "기준 0이면 증감률은 null: " + salty);
        assertEquals("ADDED", salty.get("notation").asText());
        assertTrue(salty.get("display").asText().contains("추가됨"), "표기: " + salty.get("display"));

        // 비율: 기준은 짠맛 0이라 null, 실제 3.2
        assertEquals(1, a.get("tasteRatios").size(), "tasteRatios: " + a.get("tasteRatios"));
        JsonNode ratio = a.get("tasteRatios").get(0);
        assertEquals("SWEET:SALTY", ratio.get("pair").asText());
        assertTrue(ratio.get("base").isNull());
        assertDisplay("3.2", ratio.get("actual"), "실제 비율 표시");
        assertEquals(2, a.get("changedIngredients").size(),
                "changedIngredients: " + a.get("changedIngredients"));

        // 스냅샷 이력: 방금 만든 1건, latest=true
        Resp history = get(OWNER, "/api/v1/cooking-logs/" + logId + "/snapshots");
        assertEquals(HttpStatus.OK, history.getStatusCode(), "이력 조회 실패: " + history.getBody());
        JsonNode items = json(history);
        assertEquals(1, items.size(), "이력: " + items);
        assertEquals(a.get("snapshotId").asLong(), items.get(0).get("snapshotId").asLong());
        assertTrue(items.get(0).get("latest").asBoolean());
    }

    // ---------- 케이스 2: 계수 세트 교체 후 재분석 ----------

    @Test
    void case2_reanalyzeWithNewCoefficientSet() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("TA-CASE2-재분석"));
        JsonNode created = createLog(OWNER, recipeId, 300);
        long logId = created.get("id").asLong();
        long oldSnapshotId = created.get("latestSnapshotId").asLong();

        // 계수 세트 v2를 ACTIVE로 교체 (설탕 SWEET 8.0 -> 4.0). 끝나면 반드시 원복한다.
        jdbc.update("UPDATE taste_coefficient_set SET status = 'RETIRED' WHERE version_no = 1");
        jdbc.update("INSERT INTO taste_coefficient_set (version_no, status, description) "
                + "VALUES (2, 'ACTIVE', '재분석 테스트용 v2')");
        Long set2 = jdbc.queryForObject(
                "SELECT id FROM taste_coefficient_set WHERE version_no = 2", Long.class);
        jdbc.update("INSERT INTO taste_coefficient_item (set_id, ingredient_id, taste, coefficient_per_tbsp) "
                + "VALUES (?, ?, 'SWEET', 4.0000), (?, ?, 'SALTY', 10.0000)", set2, SUGAR, set2, SOY);
        try {
            Resp res = post(OWNER, "/api/v1/cooking-logs/" + logId + "/reanalyze", null);
            assertEquals(HttpStatus.OK, res.getStatusCode(), "재분석 실패: " + res.getBody());
            JsonNode a = json(res);
            long newSnapshotId = a.get("snapshotId").asLong();
            assertTrue(newSnapshotId != oldSnapshotId, "새 스냅샷이 생성돼야 함");
            assertEquals(2, a.get("coefficientSetVersion").asInt(), "v2 계수가 적용돼야 함: " + a);
            // SWEET v2: 기준 24g x 4/12 = 8 -> 2.6667 -> 2.7, 실제 48g x 4/12 = 16 -> 5.3333 -> 5.3
            JsonNode sweet = tasteOf(a, "SWEET");
            assertDisplay("2.7", sweet.get("baseScore"), "v2 SWEET base");
            assertDisplay("5.3", sweet.get("actualScore"), "v2 SWEET actual");

            // 포인터 교체 + 이전 스냅샷 보존
            Long pointer = jdbc.queryForObject(
                    "SELECT latest_snapshot_id FROM cooking_log WHERE id = ?", Long.class, logId);
            assertEquals(newSnapshotId, pointer.longValue());
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM analysis_snapshot WHERE cooking_log_id = ?",
                    Integer.class, logId);
            assertEquals(2, count.intValue(), "스냅샷은 append-only라 2건이어야 함");

            // 이력: 생성 순 2건, 첫 건이 이전 스냅샷이고 latest는 둘째
            JsonNode items = json(get(OWNER, "/api/v1/cooking-logs/" + logId + "/snapshots"));
            assertEquals(2, items.size(), "이력: " + items);
            assertEquals(oldSnapshotId, items.get(0).get("snapshotId").asLong());
            assertFalse(items.get(0).get("latest").asBoolean());
            assertEquals(newSnapshotId, items.get(1).get("snapshotId").asLong());
            assertTrue(items.get(1).get("latest").asBoolean());

            // 이전 스냅샷 상세: v1 계수 기준 값이 그대로다
            Resp old = get(OWNER, "/api/v1/cooking-logs/" + logId + "/snapshots/" + oldSnapshotId);
            assertEquals(HttpStatus.OK, old.getStatusCode(), "이전 스냅샷 조회 실패: " + old.getBody());
            JsonNode oldBody = json(old);
            assertEquals(1, oldBody.get("coefficientSetVersion").asInt());
            assertFalse(oldBody.get("latest").asBoolean());
            assertDisplay("10.7", tasteOf(oldBody, "SWEET").get("actualScore"), "이전 스냅샷 SWEET actual");
        } finally {
            jdbc.update("DELETE FROM taste_coefficient_item WHERE set_id = ?", set2);
            jdbc.update("DELETE FROM taste_coefficient_set WHERE id = ?", set2);
            jdbc.update("UPDATE taste_coefficient_set SET status = 'ACTIVE' WHERE version_no = 1");
        }
    }

    // ---------- 케이스 3: 동시 재분석 경합 ----------

    @Test
    void case3_concurrentReanalyze() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("TA-CASE3-동시재분석"));
        JsonNode created = createLog(OWNER, recipeId, 300);
        long logId = created.get("id").asLong();
        int before = jdbc.queryForObject(
                "SELECT COUNT(*) FROM analysis_snapshot WHERE cooking_log_id = ?",
                Integer.class, logId);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Resp> call = () -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                return post(OWNER, "/api/v1/cooking-logs/" + logId + "/reanalyze", null);
            };
            Future<Resp> f1 = pool.submit(call);
            Future<Resp> f2 = pool.submit(call);
            assertTrue(ready.await(10, TimeUnit.SECONDS), "스레드 준비 실패");
            start.countDown();
            Resp r1 = f1.get(60, TimeUnit.SECONDS);
            Resp r2 = f2.get(60, TimeUnit.SECONDS);

            int ok = 0;
            int conflicts = 0;
            for (Resp r : List.of(r1, r2)) {
                if (r.getStatusCode() == HttpStatus.OK) {
                    ok++;
                } else if (r.getStatusCode() == HttpStatus.CONFLICT) {
                    conflicts++;
                    assertEquals("VERSION_CONFLICT", json(r).get("code").asText(),
                            "409 코드: " + r.getBody());
                } else {
                    throw new AssertionError("예상 밖 상태: " + r.getStatusCode() + " " + r.getBody());
                }
            }
            assertTrue(ok >= 1, "최소 하나는 성공해야 함: " + r1.getBody() + " / " + r2.getBody());
            assertEquals(2, ok + conflicts);

            int after = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM analysis_snapshot WHERE cooking_log_id = ?",
                    Integer.class, logId);
            assertEquals(before + ok, after,
                    "성공한 재분석 수만큼만 스냅샷이 늘어야 함 (낙관적 락 패배분은 롤백)");

            // 포인터는 가장 최신 스냅샷을 가리킨다
            Long pointer = jdbc.queryForObject(
                    "SELECT latest_snapshot_id FROM cooking_log WHERE id = ?", Long.class, logId);
            Long maxId = jdbc.queryForObject(
                    "SELECT MAX(id) FROM analysis_snapshot WHERE cooking_log_id = ?", Long.class, logId);
            assertEquals(maxId, pointer);
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- 케이스 4: 피드백 저장·수정 (upsert) ----------

    @Test
    void case4_feedbackUpsert() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("TA-CASE4-피드백"));
        JsonNode created = createLog(OWNER, recipeId, 300);
        long logId = created.get("id").asLong();
        long snapshotId = created.get("latestSnapshotId").asLong();

        Resp first = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/analysis/feedback",
                Map.of("helpful", true));
        assertEquals(HttpStatus.OK, first.getStatusCode(), "피드백 저장 실패: " + first.getBody());
        JsonNode f1 = json(first);
        assertEquals(snapshotId, f1.get("snapshotId").asLong(), "최신 스냅샷 대상이어야 함: " + f1);
        assertTrue(f1.get("helpful").asBoolean());

        // 같은 스냅샷에 다시 저장하면 수정(upsert): 행 1개 유지, 값만 변경
        Resp second = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/analysis/feedback",
                Map.of("helpful", false));
        assertEquals(HttpStatus.OK, second.getStatusCode(), "피드백 수정 실패: " + second.getBody());
        assertFalse(json(second).get("helpful").asBoolean());
        Integer rows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM analysis_feedback WHERE analysis_snapshot_id = ?",
                Integer.class, snapshotId);
        assertEquals(1, rows.intValue(), "스냅샷당 피드백은 1건이어야 함");
        Boolean stored = jdbc.queryForObject(
                "SELECT helpful FROM analysis_feedback WHERE analysis_snapshot_id = ?",
                Boolean.class, snapshotId);
        assertEquals(Boolean.FALSE, stored);

        // helpful 누락 -> 400
        Resp missing = patch(OWNER, "/api/v1/cooking-logs/" + logId + "/analysis/feedback", Map.of());
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode(),
                "helpful 필수 검증 실패: " + missing.getBody());
        assertEquals("VALIDATION_FAILED", json(missing).get("code").asText());
    }

    // ---------- 케이스 5: 타인 404 + 다른 기록의 스냅샷 404 ----------

    @Test
    void case5_otherUserAndCrossLog404() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("TA-CASE5-타인"));
        JsonNode createdA = createLog(OWNER, recipeId, 300);
        JsonNode createdB = createLog(OWNER, recipeId, 300);
        long logA = createdA.get("id").asLong();
        long snapshotB = createdB.get("latestSnapshotId").asLong();

        assertEquals(HttpStatus.NOT_FOUND,
                get(OTHER, "/api/v1/cooking-logs/" + logA + "/analysis").getStatusCode(), "타인 분석 조회");
        assertEquals(HttpStatus.NOT_FOUND,
                post(OTHER, "/api/v1/cooking-logs/" + logA + "/reanalyze", null).getStatusCode(), "타인 재분석");
        assertEquals(HttpStatus.NOT_FOUND,
                get(OTHER, "/api/v1/cooking-logs/" + logA + "/snapshots").getStatusCode(), "타인 이력");
        assertEquals(HttpStatus.NOT_FOUND,
                get(OTHER, "/api/v1/cooking-logs/" + logA + "/snapshots/" + snapshotB).getStatusCode(),
                "타인 스냅샷 상세");
        assertEquals(HttpStatus.NOT_FOUND,
                patch(OTHER, "/api/v1/cooking-logs/" + logA + "/analysis/feedback",
                        Map.of("helpful", true)).getStatusCode(), "타인 피드백");

        // 같은 소유자라도 다른 기록의 스냅샷을 이 기록 경로로 보면 404 (복합 FK 규칙)
        assertEquals(HttpStatus.NOT_FOUND,
                get(OWNER, "/api/v1/cooking-logs/" + logA + "/snapshots/" + snapshotB).getStatusCode(),
                "다른 기록의 스냅샷");

        // 없는 기록 -> 404
        assertEquals(HttpStatus.NOT_FOUND,
                get(OWNER, "/api/v1/cooking-logs/999999999/analysis").getStatusCode(), "없는 기록");
    }

    // ---------- 케이스 6: 차단됐던 기록의 조회에서 비율 복원 ----------

    @Test
    void case6_blockedAnalysisRestoresRatios() throws Exception {
        long recipeId = createReadyRecipe(OWNER, uniq("TA-CASE6-차단복원"));
        JsonNode created = createLog(OWNER, recipeId, null);
        long logId = created.get("id").asLong();
        long snapshotId = created.get("latestSnapshotId").asLong();
        // 전제 확인: 생성 시점부터 차단 상태
        assertEquals("MISSING_MAIN_WEIGHT_ACTUAL",
                created.get("latestSnapshot").get("blockReason").asText());

        Resp res = get(OWNER, "/api/v1/cooking-logs/" + logId + "/analysis");
        assertEquals(HttpStatus.OK, res.getStatusCode(), "차단은 오류가 아니라 200: " + res.getBody());
        JsonNode a = json(res);
        assertFalse(a.get("normalized").asBoolean());
        assertEquals("MISSING_MAIN_WEIGHT_ACTUAL", a.get("blockReason").asText());

        // 점수는 null 유지 (명세), 비율·변경 조미료는 재계산으로 복원
        JsonNode sweet = tasteOf(a, "SWEET");
        assertTrue(sweet.get("baseScore").isNull(), "차단 시 점수는 null: " + sweet);
        assertTrue(sweet.get("actualScore").isNull());
        assertEquals(1, a.get("tasteRatios").size(), "비율이 복원돼야 함: " + a.get("tasteRatios"));
        JsonNode ratio = a.get("tasteRatios").get(0);
        assertTrue(ratio.get("base").isNull(), "기준 비율은 짠맛 0이라 null: " + ratio);
        assertDisplay("3.2", ratio.get("actual"), "복원된 실제 비율");
        assertEquals(2, a.get("changedIngredients").size(),
                "변경 조미료 복원: " + a.get("changedIngredients"));

        // 스냅샷 상세 경로에서도 같은 복원이 된다
        Resp detail = get(OWNER, "/api/v1/cooking-logs/" + logId + "/snapshots/" + snapshotId);
        assertEquals(HttpStatus.OK, detail.getStatusCode(), "스냅샷 상세 실패: " + detail.getBody());
        JsonNode d = json(detail);
        assertEquals("MISSING_MAIN_WEIGHT_ACTUAL", d.get("blockReason").asText());
        assertEquals(1, d.get("tasteRatios").size(), "상세에서도 비율 복원: " + d);
        assertDisplay("3.2", d.get("tasteRatios").get(0).get("actual"), "상세 복원 비율");
    }
}
