package com.devnest.recipe.cooking;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** CookingLog 도메인 DTO 모음 (상세 설계 2단계 9~11쪽). */
public final class CookingLogDtos {

    private CookingLogDtos() {
    }

    // ---------- 요청 ----------

    /** 실제 재료 1행. 기준 버전 재료를 기본 복사한 뒤 사용자가 바꾼 최종값을 받는다. */
    public record LogIngredientInput(
            Long ingredientId,
            BigDecimal quantity,
            String unit,
            Integer sortOrder
    ) {
    }

    /** POST /cooking-logs 본문. */
    public record CreateRequest(
            Long recipeId,
            Long recipeVersionId,
            LocalDateTime cookedAt,
            BigDecimal mainWeightGActual,
            List<LogIngredientInput> ingredients,
            String memo
    ) {
    }

    /** POST /recipes/{id}/confirm-and-cook 본문. 기준 버전은 확정될 v1(또는 현재 버전)으로 고정된다. */
    public record ConfirmAndCookRequest(
            LocalDateTime cookedAt,
            BigDecimal mainWeightGActual,
            List<LogIngredientInput> ingredients,
            String memo
    ) {
    }

    /** PATCH /cooking-logs/{logId} 본문. lockVersion 필수. null 필드는 미변경 (ingredients가 오면 전체 교체 + 재분석). */
    public record PatchRequest(
            Integer lockVersion,
            String memo,
            LocalDateTime cookedAt,
            BigDecimal mainWeightGActual,
            List<LogIngredientInput> ingredients
    ) {
    }

    /** PATCH /cooking-logs/{logId}/evaluation 본문 (상세 설계 2단계 10쪽 평가 칩 DTO). */
    public record EvaluationRequest(
            String taste,
            String verdict,
            String overallNote
    ) {
    }

    // ---------- 응답 ----------

    public record LogIngredientDetail(
            Long id,
            Long ingredientId,
            String ingredientName,
            BigDecimal quantity,
            String unit,
            BigDecimal standardG,
            Integer sortOrder
    ) {
    }

    public record TasteDetail(
            String taste,
            BigDecimal baseScore,
            BigDecimal actualScore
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

    /** 분석 요약 (상세 설계 2단계 11쪽 분석 응답 DTO와 같은 형태). */
    public record SnapshotSummary(
            Long id,
            Boolean normalized,
            String blockReason,
            List<TasteDetail> tastes,
            List<TasteRatioDetail> tasteRatios,
            List<ChangedIngredientDetail> changedIngredients,
            Integer coefficientSetVersion,
            Integer conversionVersion,
            String formulaVersion,
            List<String> excludedIngredients,
            LocalDateTime createdAt
    ) {
    }

    /** 기록 본문 + 최신 스냅샷 요약. */
    public record LogResponse(
            Long id,
            Long recipeId,
            Long recipeVersionId,
            Integer recipeVersionNo,
            LocalDateTime cookedAt,
            BigDecimal mainWeightGActual,
            String memo,
            Long latestSnapshotId,
            Integer lockVersion,
            List<LogIngredientDetail> ingredients,
            SnapshotSummary latestSnapshot,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    /** 평가 저장 응답: 방금 저장한 칩과 기록의 전체 평가 목록. */
    public record EvaluationResponse(
            Long cookingLogId,
            String taste,
            String verdict,
            List<EvaluationItem> evaluations
    ) {
    }

    public record EvaluationItem(
            String taste,
            String verdict
    ) {
    }
}
