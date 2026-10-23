package com.devnest.recipe.taste;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * quantity/unit -> standard_g 변환 전담 (상세 설계 1단계 서비스 책임 분리).
 * 맛 점수 계산은 하지 않는다.
 *
 * 규칙: G는 x1, KG는 x1000으로 재료 무관 고정. 그 외 단위는 재료별 환산값(gramsPerUnit)이
 * 있을 때만 변환하고, 없으면 환산 불가(빈 Optional)로 판정한다.
 */
@Service
public class UnitConversionService {

    public Optional<BigDecimal> toGrams(SeasoningUse use) {
        if (use == null || use.quantity() == null || use.unit() == null) {
            return Optional.empty();
        }
        return switch (use.unit()) {
            case G -> Optional.of(use.quantity());
            case KG -> Optional.of(use.quantity().multiply(new BigDecimal("1000")));
            default -> {
                if (use.profile() == null || use.profile().gramsPerUnit() == null) {
                    yield Optional.empty();
                }
                BigDecimal perUnit = use.profile().gramsPerUnit().get(use.unit());
                yield perUnit == null
                        ? Optional.empty()
                        : Optional.of(use.quantity().multiply(perUnit));
            }
        };
    }
}
