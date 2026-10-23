package com.devnest.recipe.recipe;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipeStepRepository extends JpaRepository<RecipeStep, Long> {

    List<RecipeStep> findByRecipeVersion_IdOrderByStepNoAsc(Long recipeVersionId);
}
