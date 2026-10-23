package com.devnest.recipe.recipe;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
