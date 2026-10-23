package com.devnest.recipe.ingredient;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * ingredient_master 테이블.
 * category는 DDL에 CHECK가 없어(기본값 'GENERAL'만 존재) 허용값 Set 상수를 두지 않는다.
 */
@Entity
@Table(name = "ingredient_master")
@EntityListeners(AuditingEntityListener.class)
public class IngredientMaster {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "category", nullable = false, length = 30)
    private String category = "GENERAL";

    @Column(name = "is_seasoning", nullable = false)
    private Boolean seasoning = false;

    @Column(name = "is_liquid", nullable = false)
    private Boolean liquid = false;

    @Column(name = "density_g_per_ml", precision = 10, scale = 4)
    private BigDecimal densityGPerMl;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected IngredientMaster() {
    }

    public IngredientMaster(String name, String category, Boolean seasoning, Boolean liquid,
                            BigDecimal densityGPerMl) {
        this.name = name;
        this.category = category;
        this.seasoning = seasoning;
        this.liquid = liquid;
        this.densityGPerMl = densityGPerMl;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Boolean getSeasoning() { return seasoning; }
    public void setSeasoning(Boolean seasoning) { this.seasoning = seasoning; }
    public Boolean getLiquid() { return liquid; }
    public void setLiquid(Boolean liquid) { this.liquid = liquid; }
    public BigDecimal getDensityGPerMl() { return densityGPerMl; }
    public void setDensityGPerMl(BigDecimal densityGPerMl) { this.densityGPerMl = densityGPerMl; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
