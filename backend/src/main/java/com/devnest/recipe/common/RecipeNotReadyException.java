package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** 409 RECIPE_NOT_READY. READY가 아닌 레시피에 정식 조리 기록을 만들 때 (결정 3, 상세 설계 2단계 9쪽). details에 현재 상태. */
public class RecipeNotReadyException extends ApiException {

    public RecipeNotReadyException(String recipeStatus) {
        super(HttpStatus.CONFLICT, "RECIPE_NOT_READY",
                "기준 레시피가 확정된 뒤에 조리 기록을 만들 수 있습니다.",
                Map.of("recipeStatus", recipeStatus != null ? recipeStatus : ""));
    }
}
