package com.devnest.recipe.taste;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnalysisSnapshotTasteRepository extends JpaRepository<AnalysisSnapshotTaste, Long> {

    List<AnalysisSnapshotTaste> findBySnapshot_IdOrderByIdAsc(Long snapshotId);
}
