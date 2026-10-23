package com.devnest.recipe.my;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.Map;

/** My/계정 API DTO (상세 설계 2단계 13쪽). */
public final class MeDtos {

    private MeDtos() {
    }

    /** 내 정보: 표시 이름, 가입 이메일(LOCAL identity, 없으면 null), 가입일. */
    public record MeResponse(
            Long id,
            String displayName,
            String email,
            LocalDateTime createdAt) {
    }

    /** 표시 이름만 수정한다. 이메일 변경은 MVP 범위 밖(13쪽). users에 lock_version이 없어 본문에 포함하지 않는다. */
    public record UpdateMeRequest(
            @NotBlank @Size(max = 100) String displayName) {
    }

    /** 마이 탭 요약: 내 레시피 수, 조리 기록 수, 레시피 상태별 건수. */
    public record SummaryResponse(
            long recipeCount,
            long cookingLogCount,
            Map<String, Long> recipeCountByStatus) {
    }

    public record DeleteRequestResponse(
            String status) {
    }
}
