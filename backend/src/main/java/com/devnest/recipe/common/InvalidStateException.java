package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** 409 INVALID_STATE. details에 현재 상태(recipeStatus)를 담는다. */
public class InvalidStateException extends ApiException {

    public InvalidStateException(String message, String recipeStatus) {
        super(HttpStatus.CONFLICT, "INVALID_STATE", message,
                recipeStatus != null ? Map.of("recipeStatus", recipeStatus) : null);
    }
}
