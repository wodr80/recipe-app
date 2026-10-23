package com.devnest.recipe.recipe;

import com.devnest.recipe.ingredient.IngredientMaster;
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

/**
 * recipe_version 테이블. created_at만 있다.
 * 불변 객체로 설계한다: setter/수정 메서드가 없으며 값은 Builder로만 채운다.
 */
@Entity
@Table(name = "recipe_version")
@EntityListeners(AuditingEntityListener.class)
public class RecipeVersion {

    public static final Set<String> CATEGORIES =
            Set.of("STIR_FRY_GRILL", "SOUP_STEW", "RICE_NOODLE", "OTHER");
    public static final Set<String> DENOMINATOR_TYPES = Set.of("MAIN_100G");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @Column(name = "version_no", nullable = false)
    private Integer versionNo;

    @Column(name = "category", nullable = false, length = 30)
    private String category;

    @Column(name = "denominator_type", nullable = false, length = 30)
    private String denominatorType = "MAIN_100G";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "main_ingredient_id")
    private IngredientMaster mainIngredient;

    @Column(name = "main_weight_g", precision = 12, scale = 2)
    private BigDecimal mainWeightG;

    @Column(name = "serving_count", precision = 6, scale = 2)
    private BigDecimal servingCount;

    @Column(name = "confirmed_at", nullable = false)
    private LocalDateTime confirmedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RecipeVersion() {
    }

    private RecipeVersion(Builder builder) {
        this.recipe = builder.recipe;
        this.versionNo = builder.versionNo;
        this.category = builder.category;
        this.denominatorType = builder.denominatorType;
        this.mainIngredient = builder.mainIngredient;
        this.mainWeightG = builder.mainWeightG;
        this.servingCount = builder.servingCount;
        this.confirmedAt = builder.confirmedAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private Recipe recipe;
        private Integer versionNo;
        private String category;
        private String denominatorType = "MAIN_100G";
        private IngredientMaster mainIngredient;
        private BigDecimal mainWeightG;
        private BigDecimal servingCount;
        private LocalDateTime confirmedAt;

        private Builder() {
        }

        public Builder recipe(Recipe recipe) { this.recipe = recipe; return this; }
        public Builder versionNo(Integer versionNo) { this.versionNo = versionNo; return this; }
        public Builder category(String category) { this.category = category; return this; }
        public Builder denominatorType(String denominatorType) { this.denominatorType = denominatorType; return this; }
        public Builder mainIngredient(IngredientMaster mainIngredient) { this.mainIngredient = mainIngredient; return this; }
        public Builder mainWeightG(BigDecimal mainWeightG) { this.mainWeightG = mainWeightG; return this; }
        public Builder servingCount(BigDecimal servingCount) { this.servingCount = servingCount; return this; }
        public Builder confirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; return this; }

        public RecipeVersion build() {
            return new RecipeVersion(this);
        }
    }

    public Long getId() { return id; }
    public Recipe getRecipe() { return recipe; }
    public Long getRecipeId() { return recipe != null ? recipe.getId() : null; }
    public Integer getVersionNo() { return versionNo; }
    public String getCategory() { return category; }
    public String getDenominatorType() { return denominatorType; }
    public IngredientMaster getMainIngredient() { return mainIngredient; }
    public BigDecimal getMainWeightG() { return mainWeightG; }
    public BigDecimal getServingCount() { return servingCount; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
