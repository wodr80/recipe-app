package com.devnest.recipe.cooking;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CookingLogIngredientRepository extends JpaRepository<CookingLogIngredient, Long> {

    List<CookingLogIngredient> findByCookingLog_IdOrderBySortOrderAscIdAsc(Long cookingLogId);

    void deleteByCookingLog_Id(Long cookingLogId);
}
