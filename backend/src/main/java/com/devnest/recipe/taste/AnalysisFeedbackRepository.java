package com.devnest.recipe.taste;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AnalysisFeedbackRepository extends JpaRepository<AnalysisFeedback, Long> {

    /** 스냅샷당 1건 (analysis_snapshot_id UNIQUE). */
    Optional<AnalysisFeedback> findByAnalysisSnapshot_Id(Long snapshotId);
}
