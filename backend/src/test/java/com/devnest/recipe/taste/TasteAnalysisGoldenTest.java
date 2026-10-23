package com.devnest.recipe.taste;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 상세 설계 1단계 17쪽 골든 테스트 6건. 허용 오차 0.01, 전부 통과해야 머지.
 * 계수(큰술 기준)/환산 g은 v1.2 초안값: 설탕 8/12g, 미림 3/15g, 소금 10/18g, 식초 9/15g.
 * 사전 검증에서 실측값으로 교체되면 기대값도 함께 재산정한다.
 */
class TasteAnalysisGoldenTest {

    private static final BigDecimal TOL = new BigDecimal("0.01");

    private final TasteAnalysisService service = new TasteAnalysisService(new UnitConversionService());

    // --- 테스트 데이터 (초안 계수/환산) ---
    private static IngredientProfile sugar() {
        return new IngredientProfile("설탕",
                Map.of(Unit.TBSP, new BigDecimal("12")),
                Map.of(Taste.SWEET, new BigDecimal("8")));
    }

    private static IngredientProfile mirin() {
        return new IngredientProfile("미림",
                Map.of(Unit.TBSP, new BigDecimal("15")),
                Map.of(Taste.SWEET, new BigDecimal("3")));
    }

    private static IngredientProfile salt() {
        return new IngredientProfile("소금",
                Map.of(Unit.TBSP, new BigDecimal("18")),
                Map.of(Taste.SALTY, new BigDecimal("10")));
    }

    private static IngredientProfile vinegar() {
        return new IngredientProfile("식초",
                Map.of(Unit.TBSP, new BigDecimal("15")),
                Map.of(Taste.SOUR, new BigDecimal("9")));
    }

    private static SeasoningUse tbsp(IngredientProfile p, String qty) {
        return new SeasoningUse(p.name(), new BigDecimal(qty), Unit.TBSP, p);
    }

    /** GT-1 기준 제육: 돼지고기 600g, 소금 1큰술, 설탕 2큰술, 미림 2큰술 */
    private static SideInput baseJeYuk() {
        return SideInput.main100g(new BigDecimal("600"),
                List.of(tbsp(salt(), "1"), tbsp(sugar(), "2"), tbsp(mirin(), "2")));
    }

    private static void assertClose(String label, BigDecimal expected, BigDecimal actual) {
        assertNotNull(actual, label + ": 값이 null");
        assertTrue(actual.subtract(expected).abs().compareTo(TOL) <= 0,
                label + ": 기대 " + expected + " ±0.01, 실제 " + actual);
    }

    @Test
    void gt1_base() {
        AnalysisResult r = service.analyze(baseJeYuk(), baseJeYuk());
        assertTrue(r.normalized());
        assertEquals(BlockReason.NONE, r.blockReason());
        // 단맛 원합산 22.00 (설탕 24g x 8/12 = 16 + 미림 30g x 3/15 = 6)
        assertClose("GT-1 단맛", new BigDecimal("22.00"), r.score(Taste.SWEET).baseRaw());
        // 짠맛 10.00 (18g x 10/18)
        assertClose("GT-1 짠맛", new BigDecimal("10.00"), r.score(Taste.SALTY).baseRaw());
        assertClose("GT-1 단:짠 비율", new BigDecimal("2.2"), r.sweetSaltyRatioBase());
    }

    @Test
    void gt2_sugarDoubled() {
        SideInput actual = SideInput.main100g(new BigDecimal("600"),
                List.of(tbsp(salt(), "1"), tbsp(sugar(), "4"), tbsp(mirin(), "2")));
        AnalysisResult r = service.analyze(baseJeYuk(), actual);
        // 단맛 38.00 (48g x 8/12 = 32 + 6)
        assertClose("GT-2 단맛", new BigDecimal("38.00"), r.score(Taste.SWEET).actualRaw());
        assertClose("GT-2 짠맛", new BigDecimal("10.00"), r.score(Taste.SALTY).actualRaw());
        // 증감률 표시 +73%
        assertEquals(73, r.score(Taste.SWEET).changeRatePercent());
        assertTrue(r.changedIngredients().contains("설탕"));
    }

    @Test
    void gt3_normalization() {
        // 설탕 2큰술 고정, 고기만 600g -> 300g. 설탕 단맛 기여(100g당)로 검증한다.
        SideInput base = SideInput.main100g(new BigDecimal("600"), List.of(tbsp(sugar(), "2")));
        SideInput actual = SideInput.main100g(new BigDecimal("300"), List.of(tbsp(sugar(), "2")));
        AnalysisResult r = service.analyze(base, actual);
        assertTrue(r.normalized());
        // 기준 2.67 (24/600 x 100 x 8/12), 실제 5.33
        assertClose("GT-3 기준 정규화", new BigDecimal("2.67"), r.score(Taste.SWEET).baseNormalized());
        assertClose("GT-3 실제 정규화", new BigDecimal("5.33"), r.score(Taste.SWEET).actualNormalized());
    }

    @Test
    void gt4_roundingRegression() {
        // 표시용 반올림 계수(설탕 0.67, 미림 0.20)를 쓰면 24x0.67 + 30x0.20 = 22.08이 된다.
        // 정밀 경로(원본 계수/환산 g에서 BigDecimal로 도출)는 22.00 ±0.01이어야 하고 22.08이면 실패다.
        AnalysisResult r = service.analyze(baseJeYuk(), baseJeYuk());
        BigDecimal sweet = r.score(Taste.SWEET).baseRaw();
        assertClose("GT-4 단맛", new BigDecimal("22.00"), sweet);
        assertTrue(sweet.subtract(new BigDecimal("22.08")).abs().compareTo(TOL) > 0,
                "GT-4: 표시용 계수를 쓴 값 22.08이 나왔다: " + sweet);
    }

    @Test
    void gt5_missingDenominator() {
        // 기준 main 600, 실제 main NULL, 조미료는 GT-2와 동일
        SideInput actual = SideInput.main100g(null,
                List.of(tbsp(salt(), "1"), tbsp(sugar(), "4"), tbsp(mirin(), "2")));
        AnalysisResult r = service.analyze(baseJeYuk(), actual);
        assertFalse(r.normalized());
        assertEquals(BlockReason.MISSING_MAIN_WEIGHT_ACTUAL, r.blockReason());
        assertNull(r.score(Taste.SWEET).actualNormalized());
        assertNull(r.score(Taste.SWEET).baseNormalized());
        // 차단 시에도 비율 3.8(단:짠)과 변경 조미료(설탕)는 정상 도출
        assertClose("GT-5 비율", new BigDecimal("3.8"), r.sweetSaltyRatioActual());
        assertTrue(r.changedIngredients().contains("설탕"));
    }

    @Test
    void gt6_baseZeroAdded() {
        // 기준에 식초 없음(신맛 0), 실제에 식초 1큰술 추가
        SideInput actual = SideInput.main100g(new BigDecimal("600"),
                List.of(tbsp(salt(), "1"), tbsp(sugar(), "2"), tbsp(mirin(), "2"), tbsp(vinegar(), "1")));
        AnalysisResult r = service.analyze(baseJeYuk(), actual);
        // 신맛 실제 원합산 9.00 (15g x 9/15)
        assertClose("GT-6 신맛", new BigDecimal("9.00"), r.score(Taste.SOUR).actualRaw());
        assertEquals(ChangeNotation.ADDED, r.score(Taste.SOUR).notation());
        // 증감률은 NULL, 표기는 '추가됨 (0 -> 9.0)' 규칙
        assertNull(r.score(Taste.SOUR).changeRatePercent());
        assertTrue(r.score(Taste.SOUR).displayNotation().contains("0 -> 9.0"),
                "GT-6 표기: " + r.score(Taste.SOUR).displayNotation());
    }
}
