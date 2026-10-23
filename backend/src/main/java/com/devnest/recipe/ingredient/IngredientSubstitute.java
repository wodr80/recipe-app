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

/** ingredient_substitute 테이블. created_at만 있다. */
@Entity
@Table(name = "ingredient_substitute")
@EntityListeners(AuditingEntityListener.class)
public class IngredientSubstitute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private IngredientMaster ingredient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "substitute_ingredient_id", nullable = false)
    private IngredientMaster substituteIngredient;

    @Column(name = "note", length = 255)
    private String note;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected IngredientSubstitute() {
    }

    public IngredientSubstitute(IngredientMaster ingredient, IngredientMaster substituteIngredient, String note) {
        this.ingredient = ingredient;
        this.substituteIngredient = substituteIngredient;
        this.note = note;
    }

    public Long getId() { return id; }
    public IngredientMaster getIngredient() { return ingredient; }
    public void setIngredient(IngredientMaster ingredient) { this.ingredient = ingredient; }
    public IngredientMaster getSubstituteIngredient() { return substituteIngredient; }
    public void setSubstituteIngredient(IngredientMaster substituteIngredient) {
        this.substituteIngredient = substituteIngredient;
    }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
