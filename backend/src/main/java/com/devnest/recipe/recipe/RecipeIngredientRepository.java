package com.devnest.recipe.recipe;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RecipeIngredientRepository extends JpaRepository<RecipeIngredient, Long> {

    List<RecipeIngredient> findByRecipeVersion_IdOrderBySortOrderAscIdAsc(Long recipeVersionId);

    /** 초안 upsert의 전체 교체용: 특정 버전의 재료 행을 전부 지운다. */
    @Modifying
    @Query("delete from RecipeIngredient ri where ri.recipeVersion.id = :recipeVersionId")
    void deleteAllByRecipeVersionId(@Param("recipeVersionId") Long recipeVersionId);
}
