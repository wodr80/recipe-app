package com.devnest.recipe.taste;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/** analysis_feedback 테이블. 스냅샷당 1건(UNIQUE). created_at/updated_at 둘 다 있다. */
@Entity
@Table(name = "analysis_feedback")
@EntityListeners(AuditingEntityListener.class)
public class AnalysisFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_snapshot_id", nullable = false, unique = true)
    private AnalysisSnapshot analysisSnapshot;

    @Column(name = "helpful", nullable = false)
    private Boolean helpful;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected AnalysisFeedback() {
    }

    public AnalysisFeedback(AnalysisSnapshot analysisSnapshot, Boolean helpful) {
        this.analysisSnapshot = analysisSnapshot;
        this.helpful = helpful;
    }

    public Long getId() { return id; }
    public AnalysisSnapshot getAnalysisSnapshot() { return analysisSnapshot; }
    public void setAnalysisSnapshot(AnalysisSnapshot analysisSnapshot) { this.analysisSnapshot = analysisSnapshot; }
    public Boolean getHelpful() { return helpful; }
    public void setHelpful(Boolean helpful) { this.helpful = helpful; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
