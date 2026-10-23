package com.devnest.recipe.ingredient;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UnitConversionRepository extends JpaRepository<UnitConversion, Long> {

    /** (ingredient_id, from_unit)의 최대 conversion_version 행 조회를 위해 버전 내림차순으로 가져온다. */
    @Query("select uc from UnitConversion uc where uc.ingredient.id = :ingredientId and uc.fromUnit = :fromUnit "
            + "order by uc.conversionVersion desc")
    List<UnitConversion> findLatestByIngredientAndUnit(@Param("ingredientId") Long ingredientId,
                                                       @Param("fromUnit") String fromUnit,
                                                       Pageable pageable);

    /** 현재 환산 버전 (스냅샷의 conversion_version 폴백 산출용). 환산 행이 없으면 null. */
    @Query("select max(uc.conversionVersion) from UnitConversion uc")
    Integer findMaxConversionVersion();

    /** 재료 상세의 convertibleUnits 산출용: 환산 행이 존재하는 단위 목록 (중복 제거). */
    @Query("select distinct uc.fromUnit from UnitConversion uc where uc.ingredient.id = :ingredientId")
    List<String> findDistinctUnitsByIngredient(@Param("ingredientId") Long ingredientId);
}
