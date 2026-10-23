package com.devnest.recipe.recipe;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    Optional<Recipe> findByIdAndDeletedAtIsNull(Long id);

    /** owner 기준 페이지 조회(삭제되지 않은 것만). */
    @Query("select r from Recipe r where r.owner.id = :ownerId and r.deletedAt is null")
    Page<Recipe> findByOwnerIdAndDeletedAtIsNull(@Param("ownerId") Long ownerId, Pageable pageable);

    /** 목록 검색: owner + 삭제 제외 + 제목 부분일치(q) + status + tag 이름 필터. 정렬은 Pageable이 담당한다. */
    @Query("""
            select r from Recipe r
            where r.owner.id = :ownerId and r.deletedAt is null
              and (:q is null or r.title like concat('%', :q, '%'))
              and (:status is null or r.status = :status)
              and (:tag is null or exists (
                    select rt from RecipeTag rt where rt.recipe = r and rt.tag.name = :tag))
            """)
    Page<Recipe> search(@Param("ownerId") Long ownerId, @Param("q") String q,
                        @Param("status") String status, @Param("tag") String tag, Pageable pageable);

    /** 결정 5: 버전 번호·현재 포인터 갱신용 비관적 락 조회. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Recipe r where r.id = :id")
    Optional<Recipe> findByIdForUpdate(@Param("id") Long id);

    /** 마이 탭 요약용 건수 (삭제 제외). */
    long countByOwner_IdAndDeletedAtIsNull(Long ownerId);

    long countByOwner_IdAndStatusAndDeletedAtIsNull(Long ownerId, String status);

    /** 계정 삭제 요청 시 본인 레시피를 전부 소프트 삭제한다. */
    @Modifying
    @Query("update Recipe r set r.deletedAt = :now, r.updatedAt = :now "
            + "where r.owner.id = :ownerId and r.deletedAt is null")
    int softDeleteAllByOwnerId(@Param("ownerId") Long ownerId,
                               @Param("now") java.time.LocalDateTime now);
}
