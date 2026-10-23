package com.devnest.recipe.recipe;

import com.devnest.recipe.auth.User;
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

import java.time.LocalDateTime;
import java.util.Set;

/** recipe 테이블. */
@Entity
@Table(name = "recipe")
@EntityListeners(AuditingEntityListener.class)
public class Recipe {

    public static final Set<String> SOURCE_TYPES = Set.of("DIRECT", "SNS_URL");
    public static final Set<String> VISIBILITIES = Set.of("PRIVATE", "PUBLIC");
    public static final Set<String> STATUSES = Set.of("URL_ONLY", "DRAFT", "READY");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType = "DIRECT";

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Column(name = "visibility", nullable = false, length = 20)
    private String visibility = "PRIVATE";

    @Column(name = "status", nullable = false, length = 20)
    private String status = "DRAFT";

    /**
     * 복합 FK: recipe.(id, current_version_id) -&gt; recipe_version.(recipe_id, id).
     * 연관은 전부 읽기 전용(insertable=false, updatable=false)으로 둔다.
     * 자기 PK(id)가 @Id로 insertable하게 매핑돼 있어 연관 쪽 조인 컬럼에 쓰기 가능한
     * 컬럼이 섞이면 Hibernate가 "mix insertable" AnnotationException을 던지기 때문이다.
     * current_version_id 값의 읽기/쓰기는 아래 스칼라 필드(currentVersionId)가 담당하고,
     * 이 연관은 조회 전용으로만 쓴다.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "id", referencedColumnName = "recipe_id",
                    insertable = false, updatable = false),
            @JoinColumn(name = "current_version_id", referencedColumnName = "id",
                    insertable = false, updatable = false)
    })
    private RecipeVersion currentVersion;

    /** current_version_id 스칼라. 포인터 값의 읽기/쓰기는 이 필드로 한다. */
    @Column(name = "current_version_id")
    private Long currentVersionId;

    @Column(name = "current_version_no", nullable = false)
    private Integer currentVersionNo = 0;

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

    protected Recipe() {
    }

    public Recipe(User owner, String title, String sourceType, String sourceUrl,
                  String visibility, String status) {
        this.owner = owner;
        this.title = title;
        this.sourceType = sourceType;
        this.sourceUrl = sourceUrl;
        this.visibility = visibility;
        this.status = status;
    }

    /** current_version_id 단독 접근용 헬퍼. 스칼라 필드가 정본이다. */
    public Long getCurrentVersionId() {
        if (currentVersionId != null) {
            return currentVersionId;
        }
        return currentVersion != null ? currentVersion.getId() : null;
    }

    public void setCurrentVersionId(Long currentVersionId) {
        this.currentVersionId = currentVersionId;
    }

    public Long getId() { return id; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public Long getOwnerId() { return owner != null ? owner.getId() : null; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getVisibility() { return visibility; }
    public void setVisibility(String visibility) { this.visibility = visibility; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public RecipeVersion getCurrentVersion() { return currentVersion; }

    /** 포인터 교체는 이 메서드로 한다: 연관 참조와 스칼라 FK 값을 함께 맞춘다(실제 쓰기는 스칼라가 담당). */
    public void setCurrentVersion(RecipeVersion currentVersion) {
        this.currentVersion = currentVersion;
        this.currentVersionId = currentVersion != null ? currentVersion.getId() : null;
    }
    public Integer getCurrentVersionNo() { return currentVersionNo; }
    public void setCurrentVersionNo(Integer currentVersionNo) { this.currentVersionNo = currentVersionNo; }
    public Integer getLockVersion() { return lockVersion; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
