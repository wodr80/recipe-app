package com.devnest.recipe.ingredient;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IngredientSubstituteRepository extends JpaRepository<IngredientSubstitute, Long> {

    /** 대체재 목록: 기준 재료 기준, 등록 순. */
    List<IngredientSubstitute> findByIngredient_IdOrderByIdAsc(Long ingredientId);
}
