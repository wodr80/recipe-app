package com.devnest.recipe.cooking;

import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.common.VersionConflictException;
import com.devnest.recipe.cooking.CookingLogDtos.ConfirmAndCookRequest;
import com.devnest.recipe.cooking.CookingLogDtos.CreateRequest;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationRequest;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationResponse;
import com.devnest.recipe.cooking.CookingLogDtos.LogResponse;
import com.devnest.recipe.cooking.CookingLogDtos.PatchRequest;
import com.devnest.recipe.common.InvalidStateException;
import com.devnest.recipe.recipe.RecipeDtos.PageResponse;
import com.devnest.recipe.recipe.RecipeService;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * CookingLog 도메인 오케스트레이터 (트랜잭션 없음).
 * - 멱등 키 검증, confirm-and-cook의 확정 선행 처리, 낙관적 락 충돌 변환을 담당한다.
 * - 실제 저장은 CookingLogTxService의 트랜잭션에서 수행한다.
 */
@Service
public class CookingLogService {

    private final CookingLogTxService tx;
    private final RecipeService recipeService;

    public CookingLogService(CookingLogTxService tx, RecipeService recipeService) {
        this.tx = tx;
        this.recipeService = recipeService;
    }

    public LogResponse create(Long userId, CreateRequest req, String idempotencyKey) {
        requireKey(idempotencyKey);
        String hash = CookingLogTxService.requestHash("create", req.recipeId(), req.recipeVersionId(),
                req.cookedAt(), req.mainWeightGActual(), req.ingredients(), req.memo());
        try {
            return tx.create(userId, req, idempotencyKey, hash);
        } catch (DataIntegrityViolationException e) {
            // 동시 제출로 (owner, key) UNIQUE가 충돌한 경우 최초 기록의 응답으로 수렴한다.
            return tx.resolveIdempotent(userId, idempotencyKey, hash).orElseThrow(() -> e);
        }
    }

    /**
     * confirm-and-cook (상세 설계 2단계 9쪽):
     * READY면 바로 생성, DRAFT면 기존 Recipe confirm 흐름(중량 검사 포함)을 먼저 거친 뒤 v1으로 생성,
     * URL_ONLY면 409 INVALID_STATE. 확정이 막히면 기록은 만들지 않고 그 에러를 그대로 반환한다.
     */
    public LogResponse confirmAndCook(Long userId, Long recipeId, ConfirmAndCookRequest req, String idempotencyKey) {
        requireKey(idempotencyKey);
        String hash = CookingLogTxService.requestHash("confirm-and-cook", recipeId, null,
                req.cookedAt(), req.mainWeightGActual(), req.ingredients(), req.memo());

        // 멱등 재요청이면 상태와 무관하게 최초 응답을 먼저 반환한다.
        var existing = tx.resolveIdempotent(userId, idempotencyKey, hash);
        if (existing.isPresent()) {
            return existing.get();
        }

        String status = tx.checkRecipeStatus(userId, recipeId);
        if ("URL_ONLY".equals(status)) {
            throw new InvalidStateException("URL_ONLY 상태에서는 확정할 수 없습니다.", status);
        }
        if ("DRAFT".equals(status)) {
            // 기존 confirm 흐름을 그대로 쓴다. 중량 부족(MAIN_WEIGHT_REQUIRED) 등 차단 에러는 여기서 전파되고,
            // 기록은 생성되지 않는다.
            recipeService.confirm(userId, recipeId);
        }
        try {
            return tx.createAfterConfirm(userId, recipeId, req, idempotencyKey, hash);
        } catch (DataIntegrityViolationException e) {
            return tx.resolveIdempotent(userId, idempotencyKey, hash).orElseThrow(() -> e);
        }
    }

    public LogResponse getDetail(Long userId, Long logId) {
        return tx.getDetail(userId, logId);
    }

    public PageResponse<LogResponse> listMine(Long userId, Long recipeId, Pageable pageable) {
        return tx.listMine(userId, recipeId, pageable);
    }

    public PageResponse<LogResponse> listByRecipe(Long userId, Long recipeId, Pageable pageable) {
        return tx.listByRecipe(userId, recipeId, pageable);
    }

    /**
     * 수정 경합은 재분석 경로(AnalysisApiService.reanalyze)와 같은 두 형태로 나타난다:
     * 낙관적 락 실패, 그리고 재분석을 동반하는 수정에서 두 트랜잭션이 스냅샷 INSERT(FK 공유 락) 후
     * CookingLog UPDATE(배타 락)에서 맞물리는 교착 상태 패배(CannotAcquireLockException).
     * 둘 다 "동시에 같은 기록이 수정됨"이므로 409 VERSION_CONFLICT로 답한다 (결정 4).
     */
    public LogResponse patch(Long userId, Long logId, PatchRequest req) {
        try {
            return tx.patch(userId, logId, req);
        } catch (OptimisticLockingFailureException | CannotAcquireLockException e) {
            throw new VersionConflictException("다른 곳에서 먼저 수정됐습니다. 최신 상태를 다시 불러오세요.");
        }
    }

    public void delete(Long userId, Long logId) {
        tx.delete(userId, logId);
    }

    public EvaluationResponse saveEvaluation(Long userId, Long logId, EvaluationRequest req) {
        return tx.saveEvaluation(userId, logId, req);
    }

    /** Idempotency-Key는 필수다 (상세 설계 2단계 9~10쪽). */
    private void requireKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ValidationFailedException("Idempotency-Key", "Idempotency-Key header is required");
        }
        if (idempotencyKey.length() > 64) {
            throw new ValidationFailedException("Idempotency-Key", "Idempotency-Key must be at most 64 characters");
        }
    }
}
