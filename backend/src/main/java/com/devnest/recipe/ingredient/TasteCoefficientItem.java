package com.devnest.recipe.ingredient;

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

/** taste_coefficient_item 테이블. created_at만 있다. 계수는 1큰술 기준 원본값이다(결정 1). */
@Entity
@Table(name = "taste_coefficient_item")
@EntityListeners(AuditingEntityListener.class)
public class TasteCoefficientItem {

    public static final Set<String> TASTES =
            Set.of("SWEET", "SALTY", "SOUR", "SPICY", "UMAMI", "BITTER");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "set_id", nullable = false)
    private TasteCoefficientSet coefficientSet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private IngredientMaster ingredient;

    @Column(name = "taste", nullable = false, length = 20)
    private String taste;

    @Column(name = "coefficient_per_tbsp", nullable = false, precision = 12, scale = 4)
    private BigDecimal coefficientPerTbsp;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected TasteCoefficientItem() {
    }

    public TasteCoefficientItem(TasteCoefficientSet coefficientSet, IngredientMaster ingredient,
                                String taste, BigDecimal coefficientPerTbsp) {
        this.coefficientSet = coefficientSet;
        this.ingredient = ingredient;
        this.taste = taste;
        this.coefficientPerTbsp = coefficientPerTbsp;
    }

    public Long getId() { return id; }
    public TasteCoefficientSet getCoefficientSet() { return coefficientSet; }
    public void setCoefficientSet(TasteCoefficientSet coefficientSet) { this.coefficientSet = coefficientSet; }
    public IngredientMaster getIngredient() { return ingredient; }
    public void setIngredient(IngredientMaster ingredient) { this.ingredient = ingredient; }
    public String getTaste() { return taste; }
    public void setTaste(String taste) { this.taste = taste; }
    public BigDecimal getCoefficientPerTbsp() { return coefficientPerTbsp; }
    public void setCoefficientPerTbsp(BigDecimal coefficientPerTbsp) { this.coefficientPerTbsp = coefficientPerTbsp; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
