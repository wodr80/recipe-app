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
     * 연관은 전부 읽기 전용으로 두고, recipe_id/recipe_version_id 값의 읽기/쓰기는
     * 아래 스칼라 필드가 담당한다(Recipe.currentVersion과 같은 패턴: 쓰기 가능한 컬럼이
     * 한 컬럼에 섞이면 Hibernate가 "mix insertable" 예외를 던진다).
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({
            @JoinColumn(name = "recipe_id", referencedColumnName = "recipe_id",
                    insertable = false, updatable = false),
            @JoinColumn(name = "recipe_version_id", referencedColumnName = "id",
                    insertable = false, updatable = false)
    })
    private RecipeVersion recipeVersion;

    @Column(name = "recipe_id", nullable = false)
    private Long recipeId;

    @Column(name = "recipe_version_id", nullable = false)
    private Long recipeVersionId;

    @Column(name = "cooked_at", nullable = false)
    private LocalDateTime cookedAt;

    @Column(name = "main_weight_g_actual", precision = 12, scale = 2)
    private BigDecimal mainWeightGActual;

    @Column(name = "memo", length = 1000)
    private String memo;

    /**
     * 복합 FK: cooking_log.(id, latest_snapshot_id) -&gt; analysis_snapshot.(cooking_log_id, id).
     * Recipe.currentVersion과 같은 패턴이다(결정 4: 포인터로 최신 스냅샷 참조, 스냅샷은 append-only).
     * 연관은 전부 읽기 전용이고, latest_snapshot_id 값의 읽기/쓰기는 아래 스칼라 필드가 담당한다.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "id", referencedColumnName = "cooking_log_id",
                    insertable = false, updatable = false),
            @JoinColumn(name = "latest_snapshot_id", referencedColumnName = "id",
                    insertable = false, updatable = false)
    })
    private AnalysisSnapshot latestSnapshot;

    /** latest_snapshot_id 스칼라. 포인터 값의 읽기/쓰기는 이 필드로 한다. */
    @Column(name = "latest_snapshot_id")
    private Long latestSnapshotId;

    /**
     * 생성 멱등성 (상세 설계 2단계 10쪽). 보관 위치가 미확정이었는데 백엔드 착수 결정으로
     * 기록 자체에 (owner_id, idempotency_key) UNIQUE와 함께 보관한다.
     * request_hash는 최초 요청 본문의 SHA-256으로, 같은 키+다른 본문(409 IDEMPOTENCY_KEY_REUSED) 판정에 쓴다.
     */
    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    @Column(name = "request_hash", columnDefinition = "CHAR(64)")
    private String requestHash;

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
        setRecipeVersion(recipeVersion);
        this.cookedAt = cookedAt;
        this.mainWeightGActual = mainWeightGActual;
        this.memo = memo;
    }

    /** latest_snapshot_id 단독 접근용 헬퍼. 스칼라 필드가 정본이다. */
    public Long getLatestSnapshotId() {
        if (latestSnapshotId != null) {
            return latestSnapshotId;
        }
        return latestSnapshot != null ? latestSnapshot.getId() : null;
    }

    public void setLatestSnapshotId(Long latestSnapshotId) {
        this.latestSnapshotId = latestSnapshotId;
    }

    /** recipe_version_id 단독 접근용 헬퍼. 스칼라 필드가 정본이다. */
    public Long getRecipeVersionId() {
        if (recipeVersionId != null) {
            return recipeVersionId;
        }
        return recipeVersion != null ? recipeVersion.getId() : null;
    }

    public void setRecipeVersionId(Long recipeVersionId) {
        this.recipeVersionId = recipeVersionId;
    }

    public void setRecipeId(Long recipeId) {
        this.recipeId = recipeId;
    }

    public Long getId() { return id; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public Long getOwnerId() { return owner != null ? owner.getId() : null; }
    public RecipeVersion getRecipeVersion() { return recipeVersion; }

    /** 대상 버전 지정은 이 메서드로 한다: 연관 참조와 스칼라 FK 값(recipe_id/recipe_version_id)을 함께 맞춘다. */
    public void setRecipeVersion(RecipeVersion recipeVersion) {
        this.recipeVersion = recipeVersion;
        this.recipeId = recipeVersion != null ? recipeVersion.getRecipeId() : null;
        this.recipeVersionId = recipeVersion != null ? recipeVersion.getId() : null;
    }
    public Long getRecipeId() { return recipeId; }
    public LocalDateTime getCookedAt() { return cookedAt; }
    public void setCookedAt(LocalDateTime cookedAt) { this.cookedAt = cookedAt; }
    public BigDecimal getMainWeightGActual() { return mainWeightGActual; }
    public void setMainWeightGActual(BigDecimal mainWeightGActual) { this.mainWeightGActual = mainWeightGActual; }
    public String getMemo() { return memo; }
    public void setMemo(String memo) { this.memo = memo; }
    public AnalysisSnapshot getLatestSnapshot() { return latestSnapshot; }

    /** 포인터 교체는 이 메서드로 한다: 연관 참조와 스칼라 FK 값을 함께 맞춘다(실제 쓰기는 스칼라가 담당). */
    public void setLatestSnapshot(AnalysisSnapshot latestSnapshot) {
        this.latestSnapshot = latestSnapshot;
        this.latestSnapshotId = latestSnapshot != null ? latestSnapshot.getId() : null;
    }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String requestHash) { this.requestHash = requestHash; }
    public Integer getLockVersion() { return lockVersion; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
