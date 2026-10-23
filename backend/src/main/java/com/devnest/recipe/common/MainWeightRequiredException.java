package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

/** 400 MAIN_WEIGHT_REQUIRED. STIR_FRY_GRILL 확정 시 주재료 중량이 없을 때. */
public class MainWeightRequiredException extends ApiException {

    public MainWeightRequiredException(String message) {
        super(HttpStatus.BAD_REQUEST, "MAIN_WEIGHT_REQUIRED", message);
    }
}
