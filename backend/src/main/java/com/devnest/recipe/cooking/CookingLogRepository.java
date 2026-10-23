package com.devnest.recipe.cooking;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CookingLogRepository extends JpaRepository<CookingLog, Long> {

    Optional<CookingLog> findByIdAndDeletedAtIsNull(Long id);

    /** 멱등 조회: (owner, key)로 최초 생성 기록을 찾는다. 삭제된 기록도 키 점유 판정에는 포함한다. */
    Optional<CookingLog> findByOwner_IdAndIdempotencyKey(Long ownerId, String idempotencyKey);

    Page<CookingLog> findByOwner_IdAndDeletedAtIsNull(Long ownerId, Pageable pageable);

    Page<CookingLog> findByOwner_IdAndRecipeIdAndDeletedAtIsNull(Long ownerId, Long recipeId, Pageable pageable);
}
