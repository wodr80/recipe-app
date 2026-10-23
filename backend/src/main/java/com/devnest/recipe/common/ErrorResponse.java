package com.devnest.recipe.common;

/** 공통 오류 응답 껍데기. 세부 코드 체계는 상세 설계 2단계에서 확정한다. */
public record ErrorResponse(String code, String message) {
}
