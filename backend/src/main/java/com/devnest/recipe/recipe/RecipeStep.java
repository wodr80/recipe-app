package com.devnest.recipe.recipe;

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

/** recipe_step 테이블. created_at만 있다. */
@Entity
@Table(name = "recipe_step")
@EntityListeners(AuditingEntityListener.class)
public class RecipeStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_version_id", nullable = false)
    private RecipeVersion recipeVersion;

    @Column(name = "step_no", nullable = false)
    private Integer stepNo;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RecipeStep() {
    }

    public RecipeStep(RecipeVersion recipeVersion, Integer stepNo, String content) {
        this.recipeVersion = recipeVersion;
        this.stepNo = stepNo;
        this.content = content;
    }

    public Long getId() { return id; }
    public RecipeVersion getRecipeVersion() { return recipeVersion; }
    public void setRecipeVersion(RecipeVersion recipeVersion) { this.recipeVersion = recipeVersion; }
    public Integer getStepNo() { return stepNo; }
    public void setStepNo(Integer stepNo) { this.stepNo = stepNo; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
