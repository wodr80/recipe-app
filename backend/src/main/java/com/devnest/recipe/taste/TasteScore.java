package com.devnest.recipe.taste;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 맛 1종의 기준/실제 비교 결과. 중간 반올림은 하지 않으며, 반올림은 표시 시점에만 한다(결정 1).
 *
 * @param baseRaw             기준 원합산 점수 (정규화 전)
 * @param actualRaw           실제 원합산 점수 (정규화 전)
 * @param baseNormalized      기준 정규화 점수(주재료 100g당). 차단 시 null
 * @param actualNormalized    실제 정규화 점수. 차단 시 null
 * @param changeRatePercent   증감률(정수 %). RATE일 때만 값이 있고 나머지는 null
 * @param notation            표기 규칙
 */
public record TasteScore(
        BigDecimal baseRaw,
        BigDecimal actualRaw,
        BigDecimal baseNormalized,
        BigDecimal actualNormalized,
        Integer changeRatePercent,
        ChangeNotation notation
) {
    /** 화면 표기 문자열. 점수는 소수 1자리로만 반올림해 보여준다(결정 1). */
    public String displayNotation() {
        return switch (notation) {
            case ADDED -> "기준에 없던 맛이 추가됨 (0 -> " + display(actualRaw) + ")";
            case VANISHED -> "기준에 있던 맛이 사라짐 (" + display(baseRaw) + " -> 0)";
            case UNCHANGED_ZERO -> "변화 없음";
            case RATE -> (changeRatePercent >= 0 ? "+" : "") + changeRatePercent + "%";
        };
    }

    private static String display(BigDecimal v) {
        return v.setScale(1, RoundingMode.HALF_UP).toPlainString();
    }
}
