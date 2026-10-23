package com.devnest.recipe.recipe;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Recipe 도메인 DTO 모음 (상세 설계 2단계 6~8쪽). */
public final class RecipeDtos {

    private RecipeDtos() {
    }

    // ---------- 요청 ----------

    public record IngredientInput(
            Long ingredientId,
            BigDecimal quantity,
            String unit,
            String originalText,
            Boolean isMain,
            Integer sortOrder
    ) {
    }

    public record StepInput(
            Integer stepNo,
            String content
    ) {
    }

    /** POST /recipes 본문 (RecipeDraftRequest). */
    public record RecipeCreateRequest(
            @NotBlank(message = "title is required")
            @Size(max = 200, message = "title must be at most 200 characters")
            String title,
            @NotBlank(message = "category is required")
            String category,
            Long mainIngredientId,
            BigDecimal mainWeightG,
            BigDecimal servingCount,
            String sourceType,
            String sourceUrl,
            String visibility,
            @Valid List<IngredientInput> ingredients,
            @Valid List<StepInput> steps,
            List<String> tags
    ) {
    }

    /** PATCH /recipes/{id} 본문. lockVersion 필수. 제공된 항목만 수정한다. */
    public record RecipePatchRequest(
            @Size(max = 200, message = "title must be at most 200 characters")
            String title,
            String visibility,
            List<String> tags,
            Integer lockVersion
    ) {
    }

    /** POST /recipes/{id}/versions 본문. lockVersion 필수. */
    public record RecipeVersionCreateRequest(
            Integer lockVersion,
            String category,
            Long mainIngredientId,
            BigDecimal mainWeightG,
            BigDecimal servingCount,
            @Valid List<IngredientInput> ingredients,
            @Valid List<StepInput> steps
    ) {
    }

    /**
     * PUT /recipes/{id}/draft 본문. 초안 버전(version_no=0) upsert용으로
     * RecipeVersionCreateRequest와 같은 필드 구성을 쓴다. lockVersion 필수.
     * 확정(confirm)용 중량 강제 규칙은 적용하지 않는다 (B안: 차단은 confirm 시점).
     */
    public record RecipeDraftUpsertRequest(
            Integer lockVersion,
            String category,
            Long mainIngredientId,
            BigDecimal mainWeightG,
            BigDecimal servingCount,
            @Valid List<IngredientInput> ingredients,
            @Valid List<StepInput> steps
    ) {
    }

    // ---------- 응답 ----------

    public record IngredientDetail(
            Long id,
            Long ingredientId,
            String ingredientName,
            BigDecimal quantity,
            String unit,
            String originalText,
            Boolean isMain,
            Integer sortOrder,
            BigDecimal standardG
    ) {
    }

    public record StepDetail(
            Long id,
            Integer stepNo,
            String content
    ) {
    }

    /** 버전 상세 (currentVersion / draftVersion / 버전 단건 조회 공용 형태). */
    public record VersionDetail(
            Integer versionNo,
            String category,
            String denominatorType,
            Long mainIngredientId,
            BigDecimal mainWeightG,
            BigDecimal servingCount,
            LocalDateTime confirmedAt,
            List<IngredientDetail> ingredients,
            List<StepDetail> steps
    ) {
    }

    /** RecipeResponse (상세 설계 2단계 6쪽). */
    public record RecipeResponse(
            Long id,
            String title,
            String sourceType,
            String sourceUrl,
            String status,
            String visibility,
            Long currentVersionId,
            Integer currentVersionNo,
            Integer lockVersion,
            List<String> tags,
            Boolean needsStructuring,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    /** 상세 응답: RecipeResponse + currentVersion + draftVersion (+생성 시 unconvertibleIngredientIds). */
    public record RecipeDetailResponse(
            Long id,
            String title,
            String sourceType,
            String sourceUrl,
            String status,
            String visibility,
            Long currentVersionId,
            Integer currentVersionNo,
            Integer lockVersion,
            List<String> tags,
            Boolean needsStructuring,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            VersionDetail currentVersion,
            VersionDetail draftVersion,
            List<Long> unconvertibleIngredientIds
    ) {
        static RecipeDetailResponse of(RecipeResponse base, VersionDetail currentVersion,
                                       VersionDetail draftVersion, List<Long> unconvertibleIngredientIds) {
            return new RecipeDetailResponse(base.id(), base.title(), base.sourceType(), base.sourceUrl(),
                    base.status(), base.visibility(), base.currentVersionId(), base.currentVersionNo(),
                    base.lockVersion(), base.tags(), base.needsStructuring(), base.createdAt(), base.updatedAt(),
                    currentVersion, draftVersion, unconvertibleIngredientIds);
        }
    }

    /** 버전 목록 항목. */
    public record VersionSummary(
            Integer versionNo,
            LocalDateTime confirmedAt,
            String category,
            BigDecimal mainWeightG
    ) {
    }

    /** 목록 페이지 응답 (상세 설계 2단계 3쪽). */
    public record PageResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
