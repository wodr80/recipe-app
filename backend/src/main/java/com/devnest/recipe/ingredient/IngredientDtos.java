package com.devnest.recipe.ingredient;

import java.util.List;

/** Ingredient 도메인 DTO 모음 (상세 설계 2단계 12쪽). */
public final class IngredientDtos {

    private IngredientDtos() {
    }

    /** 자동완성 항목. matchedBy는 NAME / ALIAS, matchedAlias는 별칭으로 매칭됐을 때 그 별칭이다. */
    public record AutocompleteItem(
            Long id,
            String name,
            String category,
            Boolean isSeasoning,
            Boolean isLiquid,
            String matchedBy,
            String matchedAlias
    ) {
    }

    /** 재료 상세. convertibleUnits는 standard_g로 환산 가능한 단위 목록이다. */
    public record IngredientDetail(
            Long id,
            String name,
            String category,
            Boolean isSeasoning,
            Boolean isLiquid,
            List<String> convertibleUnits
    ) {
    }

    /** 대체재 항목. 별칭은 섞지 않고 표준 재료 정보와 비고만 내려준다. */
    public record SubstituteItem(
            Long id,
            String name,
            String category,
            Boolean isSeasoning,
            Boolean isLiquid,
            String note
    ) {
    }
}
