package com.devnest.recipe.ingredient;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IngredientMasterRepository extends JpaRepository<IngredientMaster, Long> {

    /** 자동완성: 이름 부분 일치 (대소문자 무시), 이름 오름차순. */
    List<IngredientMaster> findByNameContainingIgnoreCaseOrderByNameAsc(String name);
}
