package com.devnest.recipe.ingredient;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IngredientAliasRepository extends JpaRepository<IngredientAlias, Long> {

    /** 자동완성: 별칭 부분 일치 (대소문자 무시), 별칭 오름차순. */
    List<IngredientAlias> findByAliasContainingIgnoreCaseOrderByAliasAsc(String alias);
}
