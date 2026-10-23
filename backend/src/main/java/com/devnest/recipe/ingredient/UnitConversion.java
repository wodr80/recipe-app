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

/** unit_conversion 테이블. created_at만 있다. */
@Entity
@Table(name = "unit_conversion")
@EntityListeners(AuditingEntityListener.class)
public class UnitConversion {

    public static final Set<String> FROM_UNITS =
            Set.of("TBSP", "TSP", "G", "KG", "ML", "L", "PIECE", "CUP", "PINCH");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private IngredientMaster ingredient;

    @Column(name = "from_unit", nullable = false, length = 20)
    private String fromUnit;

    @Column(name = "grams_per_unit", nullable = false, precision = 12, scale = 4)
    private BigDecimal gramsPerUnit;

    @Column(name = "conversion_version", nullable = false)
    private Integer conversionVersion;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected UnitConversion() {
    }

    public UnitConversion(IngredientMaster ingredient, String fromUnit, BigDecimal gramsPerUnit,
                          Integer conversionVersion) {
        this.ingredient = ingredient;
        this.fromUnit = fromUnit;
        this.gramsPerUnit = gramsPerUnit;
        this.conversionVersion = conversionVersion;
    }

    public Long getId() { return id; }
    public IngredientMaster getIngredient() { return ingredient; }
    public void setIngredient(IngredientMaster ingredient) { this.ingredient = ingredient; }
    public String getFromUnit() { return fromUnit; }
    public void setFromUnit(String fromUnit) { this.fromUnit = fromUnit; }
    public BigDecimal getGramsPerUnit() { return gramsPerUnit; }
    public void setGramsPerUnit(BigDecimal gramsPerUnit) { this.gramsPerUnit = gramsPerUnit; }
    public Integer getConversionVersion() { return conversionVersion; }
    public void setConversionVersion(Integer conversionVersion) { this.conversionVersion = conversionVersion; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
