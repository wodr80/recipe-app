package com.devnest.recipe.ingredient;

import com.devnest.recipe.TestAuth;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ingredient API 통합 테스트 (다른 도메인과 같은 구성: MockMvc + MariaDB 유닉스 소켓).
 * 시드: 1=돼지고기(비조미료), 2=설탕(조미료, TBSP 12g/TSP 4g, 대체재 꿀), 3=간장(조미료·액체),
 *       4=대파(별칭 '실파'), 5=소금(조미료, TBSP 18g, 별칭 '천일염'), 6=꿀(조미료·액체)
 * 재료 마스터는 전역 데이터라 소유자 구분 없이 어느 인증 사용자든 조회할 수 있다.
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
class IngredientApiIntegrationTest {

    private static final long OWNER = 1L;
    private static final long OTHER = 2L;
    private static final long SUGAR = 2L;
    private static final long SOY = 3L;
    private static final long GREEN_ONION = 4L;
    private static final long SALT = 5L;
    private static final long HONEY = 6L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper om = new ObjectMapper();

    /**
     * 주의: 이 테스트 DB의 시드 한글은 저장 인코딩이 소스 리터럴과 달라, 이름·별칭 단언은
     * 소스 리터럴이 아니라 DB에 저장된 값을 기대값으로 읽어 비교한다 (기존 테스트들과 같은 전제).
     */
    private String storedName(long ingredientId) {
        return jdbc.queryForObject("SELECT name FROM ingredient_master WHERE id = ?", String.class, ingredientId);
    }

    private String storedAlias(long ingredientId) {
        return jdbc.queryForObject("SELECT alias FROM ingredient_alias WHERE ingredient_id = ?",
                String.class, ingredientId);
    }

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

    private Resp get(Long userId, String path) throws Exception {
        return execute(MockMvcRequestBuilders.get(path), userId, null);
    }

    private Resp search(Long userId, String q) throws Exception {
        return execute(MockMvcRequestBuilders.get("/api/v1/ingredients"), userId, q);
    }

    private Resp execute(MockHttpServletRequestBuilder builder, Long userId, String q) throws Exception {
        if (userId != null) {
            builder.header("Authorization", "Bearer " + TestAuth.accessToken(mvc, om, userId));
        }
        if (q != null) {
            builder.queryParam("q", q);
        }
        MvcResult result = mvc.perform(builder).andReturn();
        return new Resp(result.getResponse().getStatus(),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode json(Resp res) throws Exception {
        assertNotNull(res.getBody(), "응답 본문이 null: status=" + res.getStatusCode());
        return om.readTree(res.getBody());
    }

    private JsonNode findById(JsonNode array, long id) {
        for (JsonNode item : array) {
            if (item.get("id").asLong() == id) {
                return item;
            }
        }
        return null;
    }

    private List<String> unitList(JsonNode detail) {
        List<String> units = new ArrayList<>();
        for (JsonNode u : detail.get("convertibleUnits")) {
            units.add(u.asText());
        }
        return units;
    }

    // ---------- 케이스 1: 별칭 검색 적중 (NAME이 아닌 ALIAS로 표준 재료 반환) ----------

    @Test
    void case1_aliasAutocomplete() throws Exception {
        // 시드의 별칭은 본 재료 이름에 들어 있지 않은 문자열이라 별칭으로만 매칭돼야 한다.
        String greenOnionAlias = storedAlias(GREEN_ONION);
        Resp res = search(OWNER, greenOnionAlias);
        assertEquals(HttpStatus.OK, res.getStatusCode(), "자동완성 실패: " + res.getBody());
        JsonNode hit = findById(json(res), GREEN_ONION);
        assertNotNull(hit, "대파가 결과에 없음: " + res.getBody());
        assertEquals(storedName(GREEN_ONION), hit.get("name").asText());
        assertEquals("ALIAS", hit.get("matchedBy").asText(), "별칭 매칭은 matchedBy=ALIAS여야 함");
        assertEquals(greenOnionAlias, hit.get("matchedAlias").asText());

        String saltAlias = storedAlias(SALT);
        Resp salt = search(OTHER, saltAlias);
        assertEquals(HttpStatus.OK, salt.getStatusCode(), "자동완성 실패: " + salt.getBody());
        JsonNode saltHit = findById(json(salt), SALT);
        assertNotNull(saltHit, "소금이 결과에 없음: " + salt.getBody());
        assertEquals("ALIAS", saltHit.get("matchedBy").asText());
        assertEquals(saltAlias, saltHit.get("matchedAlias").asText());
    }

    // ---------- 케이스 2: 이름 검색은 matchedBy=NAME, q 누락은 400 ----------

    @Test
    void case2_nameAutocompleteAndMissingQuery() throws Exception {
        Resp res = search(OWNER, storedName(SUGAR));
        assertEquals(HttpStatus.OK, res.getStatusCode(), "자동완성 실패: " + res.getBody());
        JsonNode hit = findById(json(res), SUGAR);
        assertNotNull(hit, "설탕이 결과에 없음: " + res.getBody());
        assertEquals("NAME", hit.get("matchedBy").asText());
        assertTrue(hit.get("matchedAlias").isNull(), "이름 매칭은 matchedAlias가 null이어야 함");

        Resp missing = get(OWNER, "/api/v1/ingredients");
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode(), "q 누락: " + missing.getBody());
        assertEquals("VALIDATION_FAILED", json(missing).get("code").asText());

        Resp unauthenticated = search(null, "x");
        assertEquals(HttpStatus.UNAUTHORIZED, unauthenticated.getStatusCode(),
                "인증 없이는 전역 데이터도 조회 불가: " + unauthenticated.getBody());
    }

    // ---------- 케이스 3: 상세에 환산 가능 단위·조미료 여부 포함 ----------

    @Test
    void case3_detailConvertibleUnits() throws Exception {
        Resp res = get(OWNER, "/api/v1/ingredients/" + SUGAR);
        assertEquals(HttpStatus.OK, res.getStatusCode(), "상세 실패: " + res.getBody());
        JsonNode detail = json(res);
        assertEquals(storedName(SUGAR), detail.get("name").asText());
        assertTrue(detail.get("isSeasoning").asBoolean(), "설탕은 조미료여야 함");
        assertFalse(detail.get("isLiquid").asBoolean());
        List<String> units = unitList(detail);
        assertTrue(units.contains("TBSP") && units.contains("TSP"), "환산 행이 있는 단위 포함: " + units);
        assertTrue(units.contains("G") && units.contains("KG"), "G/KG는 항상 가능: " + units);
        assertFalse(units.contains("ML"), "밀도·ML 환산 행이 없으면 ML은 불가: " + units);

        Resp soy = get(OTHER, "/api/v1/ingredients/" + SOY);
        assertEquals(HttpStatus.OK, soy.getStatusCode(), "간장 상세 실패: " + soy.getBody());
        JsonNode soyDetail = json(soy);
        assertTrue(soyDetail.get("isLiquid").asBoolean(), "간장은 액체여야 함");
        assertTrue(unitList(soyDetail).contains("TBSP"));

        Resp salt = get(OWNER, "/api/v1/ingredients/" + SALT);
        assertEquals(HttpStatus.OK, salt.getStatusCode());
        assertTrue(unitList(json(salt)).contains("TBSP"), "소금은 TBSP 환산 행이 있음");

        Resp missing = get(OWNER, "/api/v1/ingredients/999999");
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode(), "없는 재료: " + missing.getBody());
        assertEquals("NOT_FOUND", json(missing).get("code").asText());
    }

    // ---------- 케이스 4: 대체재는 별칭과 섞이지 않고 방향성을 가진다 ----------

    @Test
    void case4_substitutes() throws Exception {
        Resp res = get(OWNER, "/api/v1/ingredients/" + SUGAR + "/substitutes");
        assertEquals(HttpStatus.OK, res.getStatusCode(), "대체재 실패: " + res.getBody());
        JsonNode list = json(res);
        assertEquals(1, list.size(), "설탕의 대체재는 꿀 1건: " + res.getBody());
        JsonNode sub = list.get(0);
        assertEquals(HONEY, sub.get("id").asLong());
        assertEquals(storedName(HONEY), sub.get("name").asText());
        String storedNote = jdbc.queryForObject(
                "SELECT note FROM ingredient_substitute WHERE ingredient_id = ? AND substitute_ingredient_id = ?",
                String.class, SUGAR, HONEY);
        assertEquals(storedNote, sub.get("note").asText());

        // 역방향(꿀 -> 설탕)은 등록돼 있지 않으므로 빈 목록이어야 한다 (방향성).
        Resp reverse = get(OWNER, "/api/v1/ingredients/" + HONEY + "/substitutes");
        assertEquals(HttpStatus.OK, reverse.getStatusCode());
        assertEquals(0, json(reverse).size(), "역방향 대체재는 없어야 함: " + reverse.getBody());

        Resp missing = get(OWNER, "/api/v1/ingredients/999999/substitutes");
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode(), "없는 재료의 대체재: " + missing.getBody());
    }
}
