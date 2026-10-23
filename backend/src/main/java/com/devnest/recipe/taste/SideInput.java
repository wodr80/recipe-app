package com.devnest.recipe.taste;

import java.math.BigDecimal;
import java.util.List;

/**
 * 분석 한쪽 입력.
 *
 * @param denominatorType 분모 방식. MVP는 MAIN_100G만 허용한다.
 * @param mainWeightG     주재료 중량 g. 기준은 RecipeVersion.main_weight_g, 실제는 CookingLog.main_weight_g_actual.
 *                        null이면 정규화가 차단된다(결정 2).
 * @param uses            재료 사용량 목록
 */
public record SideInput(
        String denominatorType,
        BigDecimal mainWeightG,
        List<SeasoningUse> uses
) {
    public static final String MAIN_100G = "MAIN_100G";

    public static SideInput main100g(BigDecimal mainWeightG, List<SeasoningUse> uses) {
        return new SideInput(MAIN_100G, mainWeightG, uses);
    }
}
