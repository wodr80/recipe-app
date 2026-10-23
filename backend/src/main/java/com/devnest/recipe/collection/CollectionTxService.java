package com.devnest.recipe.collection;

import com.devnest.recipe.auth.User;
import com.devnest.recipe.auth.UserRepository;
import com.devnest.recipe.collection.CollectionDtos.CollectionStatusResponse;
import com.devnest.recipe.collection.CollectionDtos.UrlSaveRequest;
import com.devnest.recipe.common.ApiException;
import com.devnest.recipe.common.InvalidStateException;
import com.devnest.recipe.common.NotFoundException;
import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.recipe.Recipe;
import com.devnest.recipe.recipe.RecipeDtos.RecipeResponse;
import com.devnest.recipe.recipe.RecipeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collection 도메인의 트랜잭션 경계 빈 (상세 설계 2단계 12쪽 - SNS URL 저장).
 * MVP의 Collection은 "수집"이다: URL 저장(recipe URL_ONLY 생성), 수집 상태 조회, 구조화 시작(상태 전이)만 담당한다.
 * 서버가 외부 URL에 접속하지 않으므로 이 단계에서는 SSRF 방어가 구현 대상이 아니다 (명세 MVP 경계).
 * 사용자 컬렉션(폴더) 테이블은 DDL에 없고 명세에도 없어 만들지 않는다.
 */
@Service
public class CollectionTxService {

    private final RecipeRepository recipeRepository;
    private final UserRepository userRepository;

    public CollectionTxService(RecipeRepository recipeRepository, UserRepository userRepository) {
        this.recipeRepository = recipeRepository;
        this.userRepository = userRepository;
    }

    /** POST /collections/url: URL + 사용자 입력 제목으로 recipe를 URL_ONLY로 생성한다. 버전은 만들지 않는다. */
    @Transactional
    public RecipeResponse saveUrl(Long userId, UrlSaveRequest req) {
        User owner = requireUser(userId);
        Map<String, Object> errors = new LinkedHashMap<>();
        if (req == null || req.url() == null || req.url().isBlank()) {
            errors.put("url", "url is required");
        } else if (req.url().trim().length() > 2048) {
            errors.put("url", "url must be at most 2048 characters");
        }
        if (req == null || req.title() == null || req.title().isBlank()) {
            errors.put("title", "title is required");
        } else if (req.title().trim().length() > 200) {
            errors.put("title", "title must be at most 200 characters");
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }
        Recipe recipe = new Recipe(owner, req.title().trim(), "SNS_URL", req.url().trim(), "PRIVATE", "URL_ONLY");
        recipe = recipeRepository.saveAndFlush(recipe);
        return buildResponse(recipe);
    }

    /** GET /recipes/{id}/collection-status: sourceUrl, status, 구조화 필요 여부. */
    @Transactional(readOnly = true)
    public CollectionStatusResponse getStatus(Long userId, Long recipeId) {
        requireUser(userId);
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        return new CollectionStatusResponse(recipe.getId(), recipe.getSourceType(), recipe.getSourceUrl(),
                recipe.getStatus(), "URL_ONLY".equals(recipe.getStatus()));
    }

    /**
     * POST /recipes/{id}/start-structuring: URL_ONLY에서 DRAFT로 전이한다.
     * 명세는 전이만 정의하므로 초안 버전(version_no=0)은 여기서 만들지 않는다.
     * URL_ONLY가 아닌 상태에서 호출하면 상태 전이 위반으로 409 INVALID_STATE다.
     */
    @Transactional
    public RecipeResponse startStructuring(Long userId, Long recipeId) {
        requireUser(userId);
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        if (!"URL_ONLY".equals(recipe.getStatus())) {
            throw new InvalidStateException("URL_ONLY 상태의 레시피만 구조화를 시작할 수 있습니다.", recipe.getStatus());
        }
        recipe.setStatus("DRAFT");
        recipeRepository.saveAndFlush(recipe);
        return buildResponse(recipe);
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "인증된 사용자를 찾을 수 없습니다."));
    }

    /** 소유자 검증 + 존재 은닉: 타인 소유·삭제됨·없음은 전부 404 (Recipe 도메인과 동일 규칙). */
    private Recipe requireOwnedRecipe(Long recipeId, Long userId) {
        Recipe recipe = recipeRepository.findByIdAndDeletedAtIsNull(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        if (!userId.equals(recipe.getOwnerId())) {
            throw NotFoundException.recipe(recipeId);
        }
        return recipe;
    }

    /** URL 저장 직후·전이 직후 응답은 태그가 없는 RecipeResponse 형태다 (RecipeTxService.buildBase와 동일 규칙). */
    private RecipeResponse buildResponse(Recipe recipe) {
        return new RecipeResponse(recipe.getId(), recipe.getTitle(), recipe.getSourceType(), recipe.getSourceUrl(),
                recipe.getStatus(), recipe.getVisibility(), recipe.getCurrentVersionId(),
                recipe.getCurrentVersionNo(), recipe.getLockVersion(), List.of(),
                "URL_ONLY".equals(recipe.getStatus()), recipe.getCreatedAt(), recipe.getUpdatedAt());
    }
}
