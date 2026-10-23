package com.devnest.recipe.recipe;

import com.devnest.recipe.auth.CurrentUserProvider;
import com.devnest.recipe.collection.CollectionDtos.CollectionStatusResponse;
import com.devnest.recipe.collection.CollectionService;
import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.cooking.CookingLogDtos.ConfirmAndCookRequest;
import com.devnest.recipe.cooking.CookingLogDtos.LogResponse;
import com.devnest.recipe.cooking.CookingLogService;
import com.devnest.recipe.recipe.RecipeDtos.PageResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeCreateRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeDetailResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeDraftUpsertRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipePatchRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeVersionCreateRequest;
import com.devnest.recipe.recipe.RecipeDtos.VersionDetail;
import com.devnest.recipe.recipe.RecipeDtos.VersionSummary;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/** Recipe / RecipeVersion API (베이스 /api/v1). 소유자 검증은 서비스에서 수행해 타인·삭제·없음을 404로 은닉한다. */
@RestController
@RequestMapping("/api/v1/recipes")
public class RecipeController {

    private static final Set<String> SORT_FIELDS = Set.of("updatedAt", "createdAt", "title");

    private final RecipeService recipeService;
    private final CookingLogService cookingLogService;
    private final CollectionService collectionService;
    private final CurrentUserProvider currentUserProvider;

    public RecipeController(RecipeService recipeService, CookingLogService cookingLogService,
                            CollectionService collectionService,
                            CurrentUserProvider currentUserProvider) {
        this.recipeService = recipeService;
        this.cookingLogService = cookingLogService;
        this.collectionService = collectionService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    public ResponseEntity<RecipeDetailResponse> create(@Valid @RequestBody RecipeCreateRequest req) {
        Long userId = currentUserProvider.currentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(recipeService.create(userId, req));
    }

    @GetMapping
    public PageResponse<RecipeResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        Long userId = currentUserProvider.currentUserId();
        if (status != null && !Recipe.STATUSES.contains(status)) {
            throw new ValidationFailedException("status", "must be one of URL_ONLY, DRAFT, READY");
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, parseSort(sort));
        return recipeService.list(userId, q, status, tag, pageable);
    }

    @GetMapping("/{id}")
    public RecipeDetailResponse get(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        return recipeService.getDetail(userId, id);
    }

    @PatchMapping("/{id}")
    public RecipeResponse patch(@PathVariable Long id, @Valid @RequestBody RecipePatchRequest req) {
        Long userId = currentUserProvider.currentUserId();
        return recipeService.patch(userId, id, req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        recipeService.delete(userId, id);
        return ResponseEntity.noContent().build();
    }

    /**
     * 초안 버전(version_no=0) upsert (SC-09 구조화 저장 연결용).
     * DRAFT에서만 허용하고, 초안이 없으면 생성한다. 확정용 중량 강제는 적용하지 않는다 (B안).
     */
    @PutMapping("/{id}/draft")
    public RecipeDetailResponse saveDraft(@PathVariable Long id,
                                          @Valid @RequestBody RecipeDraftUpsertRequest req) {
        Long userId = currentUserProvider.currentUserId();
        return recipeService.saveDraft(userId, id, req);
    }

    @PostMapping("/{id}/confirm")
    public RecipeDetailResponse confirm(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        return recipeService.confirm(userId, id);
    }

    @GetMapping("/{id}/versions")
    public List<VersionSummary> listVersions(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        return recipeService.listVersions(userId, id);
    }

    @GetMapping("/{id}/versions/{versionNo}")
    public VersionDetail getVersion(@PathVariable Long id, @PathVariable Integer versionNo) {
        Long userId = currentUserProvider.currentUserId();
        return recipeService.getVersion(userId, id, versionNo);
    }

    @PostMapping("/{id}/versions")
    public ResponseEntity<RecipeDetailResponse> createVersion(@PathVariable Long id,
                                                              @Valid @RequestBody RecipeVersionCreateRequest req) {
        Long userId = currentUserProvider.currentUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(recipeService.createVersion(userId, id, req));
    }

    /** 레시피별 조리 기록 (시도 타임라인, cookedAt desc 페이지네이션). 상세 설계 2단계 9쪽. */
    @GetMapping("/{id}/cooking-logs")
    public PageResponse<LogResponse> listCookingLogs(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long userId = currentUserProvider.currentUserId();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "cookedAt"));
        return cookingLogService.listByRecipe(userId, id, pageable);
    }

    /** DRAFT 자동 확정 + 조리 기록 생성 (상세 설계 2단계 9쪽 confirm-and-cook). Idempotency-Key 필수. */
    @PostMapping("/{id}/confirm-and-cook")
    public ResponseEntity<LogResponse> confirmAndCook(
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody ConfirmAndCookRequest req) {
        Long userId = currentUserProvider.currentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cookingLogService.confirmAndCook(userId, id, req, idempotencyKey));
    }

    /** 수집 상태 조회 (Collection 도메인, 상세 설계 2단계 12쪽): sourceUrl, status, 구조화 필요 여부. */
    @GetMapping("/{id}/collection-status")
    public CollectionStatusResponse collectionStatus(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        return collectionService.getStatus(userId, id);
    }

    /** 구조화 시작 (Collection 도메인, 상세 설계 2단계 12쪽): URL_ONLY에서 DRAFT로 전이. */
    @PostMapping("/{id}/start-structuring")
    public RecipeResponse startStructuring(@PathVariable Long id) {
        Long userId = currentUserProvider.currentUserId();
        return collectionService.startStructuring(userId, id);
    }

    /** sort=필드[,asc|desc]. 기본은 updatedAt desc. 지원 필드 외 값은 400 VALIDATION_FAILED. */
    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "updatedAt");
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        if (!SORT_FIELDS.contains(field)) {
            throw new ValidationFailedException("sort", "sort field must be one of updatedAt, createdAt, title");
        }
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length > 1 && !parts[1].isBlank()) {
            String dir = parts[1].trim();
            if ("asc".equalsIgnoreCase(dir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equalsIgnoreCase(dir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new ValidationFailedException("sort", "sort direction must be asc or desc");
            }
        } else if ("title".equals(field)) {
            direction = Sort.Direction.ASC;
        }
        return Sort.by(direction, field);
    }
}
