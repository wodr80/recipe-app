package com.devnest.recipe.recipe;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipeTagRepository extends JpaRepository<RecipeTag, RecipeTagId> {

    List<RecipeTag> findByRecipe_Id(Long recipeId);

    void deleteByRecipe_Id(Long recipeId);
}
