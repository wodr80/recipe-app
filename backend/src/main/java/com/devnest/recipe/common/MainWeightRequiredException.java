package com.devnest.recipe.common;

import org.springframework.http.HttpStatus;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 400 MAIN_WEIGHT_REQUIRED (상세 설계 2단계 8쪽 확정 검증 에러).
 * B안 (2026-10-23 확정): 초안은 중량 없이 저장하고, 확정(confirm) 시점에만 막는다.
 * details에는 필드 사유와 맛 분석 block_reason 체계의 값(MISSING_MAIN_WEIGHT_BASE)을 함께 담는다.
 */
public class MainWeightRequiredException extends ApiException {

    public MainWeightRequiredException(String message) {
        super(HttpStatus.BAD_REQUEST, "MAIN_WEIGHT_REQUIRED", message, buildDetails());
    }

    private static Map<String, Object> buildDetails() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("mainWeightG", "mainWeightG is required for STIR_FRY_GRILL before confirm");
        details.put("blockReason", "MISSING_MAIN_WEIGHT_BASE");
        return details;
    }
}
