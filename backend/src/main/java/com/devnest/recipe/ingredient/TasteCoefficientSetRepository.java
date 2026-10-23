package com.devnest.recipe.ingredient;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TasteCoefficientSetRepository extends JpaRepository<TasteCoefficientSet, Long> {

    /** 현재 ACTIVE 계수 세트 (재분석 명세의 '현재 ACTIVE 계수 세트'와 같은 기준). */
    Optional<TasteCoefficientSet> findFirstByStatusOrderByVersionNoDesc(String status);
}
