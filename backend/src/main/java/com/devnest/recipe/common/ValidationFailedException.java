package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** 400 VALIDATION_FAILED. details에 필드별 사유를 담는다. */
public class ValidationFailedException extends ApiException {

    public ValidationFailedException(Map<String, Object> details) {
        super(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "요청 검증에 실패했습니다.", details);
    }

    public ValidationFailedException(String field, String reason) {
        this(Map.of(field, reason));
    }
}
