package com.devnest.recipe.taste;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 재료의 환산값과 맛 계수(큰술 기준 원본)를 분리 보관하는 프로파일.
 * 확정 결정 1: 원본 계수(coefficientPerTbsp)와 환산 g(gramsPerUnit)를 따로 들고,
 * 1g 계수는 계산 시점에 BigDecimal로 도출한다. 표시용 반올림 계수를 저장하지 않는다.
 *
 * @param name                 재료명
 * @param gramsPerUnit         단위별 1단위당 g (unit_conversion). G/KG는 고정 환산이라 없어도 된다.
 * @param coefficientPerTbsp   큰술 1개 분량 기준 맛 계수 (taste_coefficient_item.coefficient_per_tbsp)
 */
public record IngredientProfile(
        String name,
        Map<Unit, BigDecimal> gramsPerUnit,
        Map<Taste, BigDecimal> coefficientPerTbsp
) {
    /** 큰술 1개 분량의 g. 계수를 1g 기준으로 바꿀 때의 기준값. 없으면 null. */
    public BigDecimal gramsPerTbsp() {
        return gramsPerUnit == null ? null : gramsPerUnit.get(Unit.TBSP);
    }
}
