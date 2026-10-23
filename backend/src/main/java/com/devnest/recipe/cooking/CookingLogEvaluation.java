package com.devnest.recipe.cooking;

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
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.Set;

/** cooking_log_evaluation 테이블. created_at/updated_at 둘 다 있다. */
@Entity
@Table(name = "cooking_log_evaluation")
@EntityListeners(AuditingEntityListener.class)
public class CookingLogEvaluation {

    public static final Set<String> TASTE_TYPES =
            Set.of("SWEET", "SALTY", "SOUR", "SPICY", "UMAMI", "BITTER");
    public static final Set<String> RATINGS = Set.of("WEAKER", "SIMILAR", "STRONGER");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cooking_log_id", nullable = false)
    private CookingLog cookingLog;

    @Column(name = "taste_type", nullable = false, length = 20)
    private String tasteType;

    @Column(name = "rating", nullable = false, length = 20)
    private String rating;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected CookingLogEvaluation() {
    }

    public CookingLogEvaluation(CookingLog cookingLog, String tasteType, String rating) {
        this.cookingLog = cookingLog;
        this.tasteType = tasteType;
        this.rating = rating;
    }

    public Long getId() { return id; }
    public CookingLog getCookingLog() { return cookingLog; }
    public void setCookingLog(CookingLog cookingLog) { this.cookingLog = cookingLog; }
    public String getTasteType() { return tasteType; }
    public void setTasteType(String tasteType) { this.tasteType = tasteType; }
    public String getRating() { return rating; }
    public void setRating(String rating) { this.rating = rating; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
