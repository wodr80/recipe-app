package com.devnest.recipe.recipe;

import com.devnest.recipe.ingredient.IngredientMaster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RecipeVersionRepository extends JpaRepository<RecipeVersion, Long> {

    Optional<RecipeVersion> findByRecipe_IdAndVersionNo(Long recipeId, Integer versionNo);

    List<RecipeVersion> findByRecipe_IdAndVersionNoGreaterThanEqualOrderByVersionNoDesc(
            Long recipeId, Integer versionNo);

    /**
     * 확정 전이 1회 전용 업데이트 (결정: RecipeVersion 불변 설계 유지).
     * 내용 필드(category, 재료 등)는 건드리지 않고 version_no 0→확정 번호와 confirmed_at만 바꾼다.
     * 엔티티에 setter를 열지 않기 위해 벌크 JPQL로 수행한다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RecipeVersion v set v.versionNo = :newVersionNo, v.confirmedAt = :confirmedAt "
            + "where v.id = :id and v.versionNo = 0")
    int confirmDraft(@Param("id") Long id, @Param("newVersionNo") Integer newVersionNo,
                     @Param("confirmedAt") LocalDateTime confirmedAt);

    /**
     * 초안(version_no=0) upsert 전용 내용 교체 업데이트 (confirmDraft와 같은 이유로 벌크 JPQL).
     * category·주재료·중량·인분만 바꾸고 version_no·confirmed_at·denominator_type은 건드리지 않는다.
     * 재료·순서 행 교체는 호출자가 별도로 수행한다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RecipeVersion v set v.category = :category, v.mainIngredient = :mainIngredient, "
            + "v.mainWeightG = :mainWeightG, v.servingCount = :servingCount "
            + "where v.id = :id and v.versionNo = 0")
    int updateDraftContent(@Param("id") Long id, @Param("category") String category,
                           @Param("mainIngredient") IngredientMaster mainIngredient,
                           @Param("mainWeightG") BigDecimal mainWeightG,
                           @Param("servingCount") BigDecimal servingCount);
}
