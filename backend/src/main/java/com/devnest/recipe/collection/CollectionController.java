package com.devnest.recipe.collection;

import com.devnest.recipe.auth.CurrentUserProvider;
import com.devnest.recipe.collection.CollectionDtos.UrlSaveRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Collection API 중 컬렉션 베이스 경로 (상세 설계 2단계 12쪽). 나머지 2개는 /recipes/{id} 하위라 RecipeController에 둔다. */
@RestController
@RequestMapping("/api/v1/collections")
public class CollectionController {

    private final CollectionService collectionService;
    private final CurrentUserProvider currentUserProvider;

    public CollectionController(CollectionService collectionService, CurrentUserProvider currentUserProvider) {
        this.collectionService = collectionService;
        this.currentUserProvider = currentUserProvider;
    }

    /** SNS URL 저장. recipe를 URL_ONLY로 생성하고 서버가 원문을 가져오지 않는다. */
    @PostMapping("/url")
    public ResponseEntity<RecipeResponse> saveUrl(@RequestBody(required = false) UrlSaveRequest req) {
        Long userId = currentUserProvider.currentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(collectionService.saveUrl(userId, req));
    }
}
