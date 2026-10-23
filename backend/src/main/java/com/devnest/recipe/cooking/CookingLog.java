package com.devnest.recipe.cooking;

import com.devnest.recipe.auth.User;
import com.devnest.recipe.recipe.RecipeVersion;
import com.devnest.recipe.taste.AnalysisSnapshot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** cooking_log 테이블. */
@Entity
@Table(name = "cooking_log")
@EntityListeners(AuditingEntityListener.class)
public class CookingLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    /**
     * 복합 FK: cooking_log.(recipe_id, recipe_version_id) -&gt; recipe_version.(recipe_id, id).
     * recipe_id 단독 접근은 아래 읽기 전용 recipeId 필드를 쓴다.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({
            @JoinColumn(name = "recipe_id", referencedColumnName = "recipe_id"),
            @JoinColumn(name = "recipe_version_id", referencedColumnName = "id")
    })
    private RecipeVersion recipeVersion;

    @Column(name = "recipe_id", insertable = false, updatable = false)
    private Long recipeId;

    @Column(name = "cooked_at", nullable = false)
    private LocalDateTime cookedAt;

    @Column(name = "main_weight_g_actual", precision = 12, scale = 2)
    private BigDecimal mainWeightGActual;

    @Column(name = "memo", length = 1000)
    private String memo;

    /**
     * 복합 FK: cooking_log.(id, latest_snapshot_id) -&gt; analysis_snapshot.(cooking_log_id, id).
     * Recipe.currentVersion과 같은 패턴이다(결정 4: 포인터로 최신 스냅샷 참조, 스냅샷은 append-only).
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "id", referencedColumnName = "cooking_log_id",
                    insertable = false, updatable = false),
            @JoinColumn(name = "latest_snapshot_id", referencedColumnName = "id")
    })
    private AnalysisSnapshot latestSnapshot;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Integer lockVersion;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected CookingLog() {
    }

    public CookingLog(User owner, RecipeVersion recipeVersion, LocalDateTime cookedAt,
                      BigDecimal mainWeightGActual, String memo) {
        this.owner = owner;
        this.recipeVersion = recipeVersion;
        this.cookedAt = cookedAt;
        this.mainWeightGActual = mainWeightGActual;
        this.memo = memo;
    }

    /** latest_snapshot_id 단독 접근용 헬퍼. */
    public Long getLatestSnapshotId() {
        return latestSnapshot != null ? latestSnapshot.getId() : null;
    }

    /** recipe_version_id 단독 접근용 헬퍼. */
    public Long getRecipeVersionId() {
        return recipeVersion != null ? recipeVersion.getId() : null;
    }

    public Long getId() { return id; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public Long getOwnerId() { return owner != null ? owner.getId() : null; }
    public RecipeVersion getRecipeVersion() { return recipeVersion; }
    public void setRecipeVersion(RecipeVersion recipeVersion) { this.recipeVersion = recipeVersion; }
    public Long getRecipeId() { return recipeId; }
    public LocalDateTime getCookedAt() { return cookedAt; }
    public void setCookedAt(LocalDateTime cookedAt) { this.cookedAt = cookedAt; }
    public BigDecimal getMainWeightGActual() { return mainWeightGActual; }
    public void setMainWeightGActual(BigDecimal mainWeightGActual) { this.mainWeightGActual = mainWeightGActual; }
    public String getMemo() { return memo; }
    public void setMemo(String memo) { this.memo = memo; }
    public AnalysisSnapshot getLatestSnapshot() { return latestSnapshot; }
    public void setLatestSnapshot(AnalysisSnapshot latestSnapshot) { this.latestSnapshot = latestSnapshot; }
    public Integer getLockVersion() { return lockVersion; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
