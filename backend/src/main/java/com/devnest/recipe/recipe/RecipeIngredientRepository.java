package com.devnest.recipe.recipe;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipeIngredientRepository extends JpaRepository<RecipeIngredient, Long> {

    List<RecipeIngredient> findByRecipeVersion_IdOrderBySortOrderAscIdAsc(Long recipeVersionId);
}
