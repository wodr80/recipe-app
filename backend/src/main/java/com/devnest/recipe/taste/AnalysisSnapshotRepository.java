package com.devnest.recipe.taste;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnalysisSnapshotRepository extends JpaRepository<AnalysisSnapshot, Long> {

    /** 스냅샷 이력 (append-only, 생성 순 = id 오름차순). */
    List<AnalysisSnapshot> findByCookingLog_IdOrderByIdAsc(Long cookingLogId);
}
