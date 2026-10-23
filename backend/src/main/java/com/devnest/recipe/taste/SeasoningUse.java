package com.devnest.recipe.taste;

import java.math.BigDecimal;

/** 한쪽(기준/실제)의 재료 사용량 1건. profile이 없으면 분석에서 제외 재료로 처리한다. */
public record SeasoningUse(
        String ingredientName,
        BigDecimal quantity,
        Unit unit,
        IngredientProfile profile
) {
}
