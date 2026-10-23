package com.devnest.recipe.taste;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * TasteAnalysis 도메인 DTO 모음 (상세 설계 2단계 11쪽).
 *
 * 표시 규칙 (결정 1): 이 도메인의 응답은 점수·비율을 소수 1자리로 반올림해 내려주고,
 * 증감률은 정수 %와 표기(notation/display)를 서버가 함께 제공한다.
 * 저장 스냅샷의 원 정밀도가 필요한 응답(CookingLog 상세의 SnapshotSummary)과는 역할이 다르다.
 * 차단 스냅샷은 점수가 null이며, 비율·변경 조미료·표기는 저장된 재료의 재계산으로 복원한다.
 */
public final class AnalysisDtos {

    private AnalysisDtos() {
    }

    // ---------- 요청 ----------

    /** PATCH /cooking-logs/{logId}/analysis/feedback 본문. 대상은 최신 스냅샷이다. */
    public record FeedbackRequest(
            Boolean helpful
    ) {
    }

    // ---------- 응답 ----------

    /** 맛 1종의 표시용 비교. 점수는 소수 1자리, 증감률은 정수(결정 1). */
    public record TasteScoreDetail(
            String taste,
            BigDecimal baseScore,
            BigDecimal actualScore,
            Integer changeRatePercent,
            String notation,
            String display
    ) {
    }

    public record TasteRatioDetail(
            String pair,
            BigDecimal base,
            BigDecimal actual
    ) {
    }

    public record ChangedIngredientDetail(
            String name,
            String baseQty,
            String actualQty
    ) {
    }

    /** 분석 결과 응답 (상세 설계 2단계 11쪽 분석 응답 DTO). */
    public record AnalysisResponse(
            Long snapshotId,
            Long cookingLogId,
            Boolean latest,
            Boolean normalized,
            String blockReason,
            List<TasteScoreDetail> tastes,
            List<TasteRatioDetail> tasteRatios,
            List<ChangedIngredientDetail> changedIngredients,
            Integer coefficientSetVersion,
            Integer conversionVersion,
            String formulaVersion,
            List<String> excludedIngredients,
            LocalDateTime createdAt
    ) {
    }

    /** 스냅샷 이력 목록 항목. 상세는 GET /snapshots/{snapshotId}의 AnalysisResponse로 본다. */
    public record SnapshotSummaryItem(
            Long snapshotId,
            Boolean latest,
            Boolean normalized,
            String blockReason,
            Integer coefficientSetVersion,
            Integer conversionVersion,
            String formulaVersion,
            LocalDateTime createdAt
    ) {
    }

    /** 분석 피드백 저장 응답. 피드백은 스냅샷당 1건이며 수정 가능하다. */
    public record FeedbackResponse(
            Long cookingLogId,
            Long snapshotId,
            Boolean helpful,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }
}
