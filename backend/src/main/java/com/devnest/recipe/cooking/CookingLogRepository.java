package com.devnest.recipe.cooking;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CookingLogRepository extends JpaRepository<CookingLog, Long> {

    Optional<CookingLog> findByIdAndDeletedAtIsNull(Long id);

    /** 멱등 조회: (owner, key)로 최초 생성 기록을 찾는다. 삭제된 기록도 키 점유 판정에는 포함한다. */
    Optional<CookingLog> findByOwner_IdAndIdempotencyKey(Long ownerId, String idempotencyKey);

    Page<CookingLog> findByOwner_IdAndDeletedAtIsNull(Long ownerId, Pageable pageable);

    Page<CookingLog> findByOwner_IdAndRecipeIdAndDeletedAtIsNull(Long ownerId, Long recipeId, Pageable pageable);

    /** 마이 탭 요약용 건수 (삭제 제외). */
    long countByOwner_IdAndDeletedAtIsNull(Long ownerId);

    /** 계정 삭제 요청 시 본인 조리 기록을 전부 소프트 삭제한다. */
    @Modifying
    @Query("update CookingLog c set c.deletedAt = :now where c.owner.id = :ownerId and c.deletedAt is null")
    int softDeleteAllByOwnerId(@Param("ownerId") Long ownerId, @Param("now") LocalDateTime now);
}
