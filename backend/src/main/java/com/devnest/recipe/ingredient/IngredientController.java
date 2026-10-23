package com.devnest.recipe.ingredient;

import com.devnest.recipe.ingredient.IngredientDtos.AutocompleteItem;
import com.devnest.recipe.ingredient.IngredientDtos.IngredientDetail;
import com.devnest.recipe.ingredient.IngredientDtos.SubstituteItem;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Ingredient API (베이스 /api/v1, 상세 설계 2단계 12쪽). 재료 마스터는 전역 데이터라 소유자 검증이 없다. */
@RestController
@RequestMapping("/api/v1/ingredients")
public class IngredientController {

    private final IngredientService ingredientService;

    public IngredientController(IngredientService ingredientService) {
        this.ingredientService = ingredientService;
    }

    /** 재료 자동완성. 이름과 별칭을 함께 검색해 표준 재료를 돌려준다. */
    @GetMapping
    public List<AutocompleteItem> autocomplete(@RequestParam(required = false) String q) {
        return ingredientService.autocomplete(q);
    }

    /** 재료 상세 (convertibleUnits 포함). */
    @GetMapping("/{ingredientId}")
    public IngredientDetail getDetail(@PathVariable Long ingredientId) {
        return ingredientService.getDetail(ingredientId);
    }

    /** 대체 가능 재료 목록. */
    @GetMapping("/{ingredientId}/substitutes")
    public List<SubstituteItem> listSubstitutes(@PathVariable Long ingredientId) {
        return ingredientService.listSubstitutes(ingredientId);
    }
}
