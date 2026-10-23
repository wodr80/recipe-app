package com.devnest.recipe.taste;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

/** analysis_snapshot_taste 테이블. created_at만 있다. */
@Entity
@Table(name = "analysis_snapshot_taste")
@EntityListeners(AuditingEntityListener.class)
public class AnalysisSnapshotTaste {

    public static final Set<String> TASTES =
            Set.of("SWEET", "SALTY", "SOUR", "SPICY", "UMAMI", "BITTER");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snapshot_id", nullable = false)
    private AnalysisSnapshot snapshot;

    @Column(name = "taste", nullable = false, length = 20)
    private String taste;

    @Column(name = "base_score", precision = 14, scale = 4)
    private BigDecimal baseScore;

    @Column(name = "actual_score", precision = 14, scale = 4)
    private BigDecimal actualScore;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AnalysisSnapshotTaste() {
    }

    public AnalysisSnapshotTaste(AnalysisSnapshot snapshot, String taste,
                                 BigDecimal baseScore, BigDecimal actualScore) {
        this.snapshot = snapshot;
        this.taste = taste;
        this.baseScore = baseScore;
        this.actualScore = actualScore;
    }

    public Long getId() { return id; }
    public AnalysisSnapshot getSnapshot() { return snapshot; }
    public void setSnapshot(AnalysisSnapshot snapshot) { this.snapshot = snapshot; }
    public String getTaste() { return taste; }
    public void setTaste(String taste) { this.taste = taste; }
    public BigDecimal getBaseScore() { return baseScore; }
    public void setBaseScore(BigDecimal baseScore) { this.baseScore = baseScore; }
    public BigDecimal getActualScore() { return actualScore; }
    public void setActualScore(BigDecimal actualScore) { this.actualScore = actualScore; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
