package com.devnest.recipe.cooking;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CookingLogEvaluationRepository extends JpaRepository<CookingLogEvaluation, Long> {

    Optional<CookingLogEvaluation> findByCookingLog_IdAndTasteType(Long cookingLogId, String tasteType);

    List<CookingLogEvaluation> findByCookingLog_IdOrderByIdAsc(Long cookingLogId);
}
