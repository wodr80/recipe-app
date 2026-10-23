package com.devnest.recipe.recipe;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/** recipe_tag 복합 PK (recipe_id, tag_id). */
@Embeddable
public class RecipeTagId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "recipe_id")
    private Long recipeId;

    @Column(name = "tag_id")
    private Long tagId;

    public RecipeTagId() {
    }

    public RecipeTagId(Long recipeId, Long tagId) {
        this.recipeId = recipeId;
        this.tagId = tagId;
    }

    public Long getRecipeId() { return recipeId; }
    public void setRecipeId(Long recipeId) { this.recipeId = recipeId; }
    public Long getTagId() { return tagId; }
    public void setTagId(Long tagId) { this.tagId = tagId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        RecipeTagId other = (RecipeTagId) o;
        return Objects.equals(recipeId, other.recipeId) && Objects.equals(tagId, other.tagId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(recipeId, tagId);
    }
}
