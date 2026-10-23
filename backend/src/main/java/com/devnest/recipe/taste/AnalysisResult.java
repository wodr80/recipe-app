package com.devnest.recipe.taste;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * TasteAnalysisService의 순수 계산 결과. AnalysisSnapshotService가 이 결과를 스냅샷으로 저장한다.
 *
 * @param normalized          정규화 점수가 계산됐는지 여부
 * @param blockReason         차단 사유 (NONE이면 정상)
 * @param scores              맛별 비교 결과
 * @param sweetSaltyRatioBase   기준 단:짠 비율 (원합산 기준, 짠맛 0이면 null)
 * @param sweetSaltyRatioActual 실제 단:짠 비율
 * @param changedIngredients  기준과 g이 달라진 재료명 목록
 * @param excludedIngredients 환산값/계수가 없어 계산에서 제외된 재료명 목록
 */
public record AnalysisResult(
        boolean normalized,
        BlockReason blockReason,
        Map<Taste, TasteScore> scores,
        BigDecimal sweetSaltyRatioBase,
        BigDecimal sweetSaltyRatioActual,
        List<String> changedIngredients,
        List<String> excludedIngredients
) {
    public TasteScore score(Taste taste) {
        return scores.get(taste);
    }
}
