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

/** recipe_ingredient 테이블. created_at만 있다. */
@Entity
@Table(name = "recipe_ingredient")
@EntityListeners(AuditingEntityListener.class)
public class RecipeIngredient {

    public static final Set<String> UNITS =
            Set.of("TBSP", "TSP", "G", "KG", "ML", "L", "PIECE", "CUP", "PINCH");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_version_id", nullable = false)
    private RecipeVersion recipeVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private IngredientMaster ingredient;

    @Column(name = "quantity", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(name = "unit", nullable = false, length = 20)
    private String unit;

    @Column(name = "original_text", length = 100)
    private String originalText;

    @Column(name = "is_main", nullable = false)
    private Boolean main = false;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "standard_g", precision = 14, scale = 4)
    private BigDecimal standardG;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RecipeIngredient() {
    }

    public RecipeIngredient(RecipeVersion recipeVersion, IngredientMaster ingredient,
                            BigDecimal quantity, String unit, String originalText,
                            Boolean main, Integer sortOrder, BigDecimal standardG) {
        this.recipeVersion = recipeVersion;
        this.ingredient = ingredient;
        this.quantity = quantity;
        this.unit = unit;
        this.originalText = originalText;
        this.main = main;
        this.sortOrder = sortOrder;
        this.standardG = standardG;
    }

    public Long getId() { return id; }
    public RecipeVersion getRecipeVersion() { return recipeVersion; }
    public void setRecipeVersion(RecipeVersion recipeVersion) { this.recipeVersion = recipeVersion; }
    public IngredientMaster getIngredient() { return ingredient; }
    public void setIngredient(IngredientMaster ingredient) { this.ingredient = ingredient; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public String getOriginalText() { return originalText; }
    public void setOriginalText(String originalText) { this.originalText = originalText; }
    public Boolean getMain() { return main; }
    public void setMain(Boolean main) { this.main = main; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public BigDecimal getStandardG() { return standardG; }
    public void setStandardG(BigDecimal standardG) { this.standardG = standardG; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
