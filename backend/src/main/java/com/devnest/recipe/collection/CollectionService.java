package com.devnest.recipe.collection;

import com.devnest.recipe.collection.CollectionDtos.CollectionStatusResponse;
import com.devnest.recipe.collection.CollectionDtos.UrlSaveRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeResponse;
import org.springframework.stereotype.Service;

/**
 * Collection 도메인 오케스트레이터 (트랜잭션 없음).
 * 상세 설계 2단계 12쪽의 Collection은 SNS URL "수집"이다 (사용자 컬렉션/폴더가 아니다).
 * 실제 작업은 CollectionTxService가 수행한다.
 */
@Service
public class CollectionService {

    private final CollectionTxService tx;

    public CollectionService(CollectionTxService tx) {
        this.tx = tx;
    }

    public RecipeResponse saveUrl(Long userId, UrlSaveRequest req) {
        return tx.saveUrl(userId, req);
    }

    public CollectionStatusResponse getStatus(Long userId, Long recipeId) {
        return tx.getStatus(userId, recipeId);
    }

    public RecipeResponse startStructuring(Long userId, Long recipeId) {
        return tx.startStructuring(userId, recipeId);
    }
}
