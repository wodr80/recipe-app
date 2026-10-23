package com.devnest.recipe.cooking;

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

/** cooking_log_ingredient 테이블. created_at만 있다. */
@Entity
@Table(name = "cooking_log_ingredient")
@EntityListeners(AuditingEntityListener.class)
public class CookingLogIngredient {

    public static final Set<String> UNITS =
            Set.of("TBSP", "TSP", "G", "KG", "ML", "L", "PIECE", "CUP", "PINCH");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cooking_log_id", nullable = false)
    private CookingLog cookingLog;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private IngredientMaster ingredient;

    @Column(name = "quantity", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(name = "unit", nullable = false, length = 20)
    private String unit;

    @Column(name = "standard_g", precision = 14, scale = 4)
    private BigDecimal standardG;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CookingLogIngredient() {
    }

    public CookingLogIngredient(CookingLog cookingLog, IngredientMaster ingredient,
                                BigDecimal quantity, String unit, BigDecimal standardG, Integer sortOrder) {
        this.cookingLog = cookingLog;
        this.ingredient = ingredient;
        this.quantity = quantity;
        this.unit = unit;
        this.standardG = standardG;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public CookingLog getCookingLog() { return cookingLog; }
    public void setCookingLog(CookingLog cookingLog) { this.cookingLog = cookingLog; }
    public IngredientMaster getIngredient() { return ingredient; }
    public void setIngredient(IngredientMaster ingredient) { this.ingredient = ingredient; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getStandardG() { return standardG; }
    public void setStandardG(BigDecimal standardG) { this.standardG = standardG; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
