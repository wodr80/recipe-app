package com.devnest.recipe.common;

import java.util.Map;

/** 공통 오류 응답 포맷 (상세 설계 2단계 3쪽 확정): {code, message, details}. details가 없으면 null. */
public record ErrorResponse(String code, String message, Map<String, Object> details) {

    public ErrorResponse(String code, String message) {
        this(code, message, null);
    }
}
