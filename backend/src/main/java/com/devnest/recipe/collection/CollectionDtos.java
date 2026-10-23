package com.devnest.recipe.collection;

/** Collection 도메인 DTO 모음 (상세 설계 2단계 12쪽 - SNS URL 저장). */
public final class CollectionDtos {

    private CollectionDtos() {
    }

    /** POST /collections/url 본문. URL과 사용자 입력 제목만 받는다 (서버가 원문을 가져오지 않는다). */
    public record UrlSaveRequest(
            String url,
            String title
    ) {
    }

    /** GET /recipes/{id}/collection-status 응답. needsStructuring은 status에서 도출한 값이다. */
    public record CollectionStatusResponse(
            Long recipeId,
            String sourceType,
            String sourceUrl,
            String status,
            Boolean needsStructuring
    ) {
    }
}
