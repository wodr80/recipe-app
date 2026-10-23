package com.devnest.recipe.cooking;

import com.devnest.recipe.auth.CurrentUserProvider;
import com.devnest.recipe.cooking.CookingLogDtos.ConfirmAndCookRequest;
import com.devnest.recipe.cooking.CookingLogDtos.CreateRequest;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationRequest;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationResponse;
import com.devnest.recipe.cooking.CookingLogDtos.LogResponse;
import com.devnest.recipe.cooking.CookingLogDtos.PatchRequest;
import com.devnest.recipe.recipe.RecipeDtos.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 조리 기록 API (상세 설계 2단계 9~10쪽).
 * 사용자 식별은 임시 X-User-Id 어댑터(CurrentUserProvider)를 그대로 쓴다.
 */
@RestController
@RequestMapping("/api/v1/cooking-logs")
public class CookingLogController {

    private final CookingLogService service;
    private final CurrentUserProvider currentUser;

    public CookingLogController(CookingLogService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<LogResponse> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(currentUser.currentUserId(), req, idempotencyKey));
    }

    @GetMapping("/{logId}")
    public LogResponse getDetail(@PathVariable Long logId) {
        return service.getDetail(currentUser.currentUserId(), logId);
    }

    /** 내 조리 기록 목록. recipeId가 오면 그 레시피로 필터. 기본 정렬 cookedAt desc. */
    @GetMapping
    public PageResponse<LogResponse> listMine(
            @RequestParam(required = false) Long recipeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listMine(currentUser.currentUserId(), recipeId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "cookedAt")));
    }

    @PatchMapping("/{logId}")
    public LogResponse patch(@PathVariable Long logId, @RequestBody PatchRequest req) {
        return service.patch(currentUser.currentUserId(), logId, req);
    }

    @DeleteMapping("/{logId}")
    public ResponseEntity<Void> delete(@PathVariable Long logId) {
        service.delete(currentUser.currentUserId(), logId);
        return ResponseEntity.noContent().build();
    }

    /** 평가 칩 저장 (명세: PATCH, DTO는 taste + verdict). upsert. */
    @PatchMapping("/{logId}/evaluation")
    public EvaluationResponse saveEvaluation(@PathVariable Long logId, @RequestBody EvaluationRequest req) {
        return service.saveEvaluation(currentUser.currentUserId(), logId, req);
    }
}
