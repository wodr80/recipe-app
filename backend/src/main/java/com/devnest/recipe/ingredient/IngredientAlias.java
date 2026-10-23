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

import java.time.LocalDateTime;

/** ingredient_alias 테이블. created_at만 있다. */
@Entity
@Table(name = "ingredient_alias")
@EntityListeners(AuditingEntityListener.class)
public class IngredientAlias {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private IngredientMaster ingredient;

    @Column(name = "alias", nullable = false, length = 100)
    private String alias;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected IngredientAlias() {
    }

    public IngredientAlias(IngredientMaster ingredient, String alias) {
        this.ingredient = ingredient;
        this.alias = alias;
    }

    public Long getId() { return id; }
    public IngredientMaster getIngredient() { return ingredient; }
    public void setIngredient(IngredientMaster ingredient) { this.ingredient = ingredient; }
    public String getAlias() { return alias; }
    public void setAlias(String alias) { this.alias = alias; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
