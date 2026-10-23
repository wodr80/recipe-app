package com.devnest.recipe.recipe;

import com.devnest.recipe.common.VersionConflictException;
import com.devnest.recipe.common.VersionCreateConflictException;
import com.devnest.recipe.recipe.RecipeDtos.PageResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeCreateRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeDetailResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeDraftUpsertRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipePatchRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeVersionCreateRequest;
import com.devnest.recipe.recipe.RecipeDtos.VersionDetail;
import com.devnest.recipe.recipe.RecipeDtos.VersionSummary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Recipe 도메인 오케스트레이터 (트랜잭션 밖).
 * 실제 작업은 트랜잭션 빈 RecipeTxService가 수행한다.
 * 결정 5: confirm·버전 생성은 경합 예외(낙관적 락/UNIQUE 충돌/비관적 락 실패) 시
 * 새 트랜잭션으로 최대 3회 재시도하고, 모두 실패하면 409 VERSION_CREATE_CONFLICT를 반환한다.
 * 사전 검사에서 걸리는 상태·lockVersion 위반은 재시도하지 않는다.
 */
@Service
public class RecipeService {

    private static final int MAX_ATTEMPTS = 3;

    private final RecipeTxService tx;

    public RecipeService(RecipeTxService tx) {
        this.tx = tx;
    }

    public RecipeDetailResponse create(Long userId, RecipeCreateRequest req) {
        return tx.create(userId, req);
    }

    public PageResponse<RecipeResponse> list(Long userId, String q, String status, String tag, Pageable pageable) {
        return tx.list(userId, q, status, tag, pageable);
    }

    public RecipeDetailResponse getDetail(Long userId, Long recipeId) {
        return tx.getDetail(userId, recipeId);
    }

    public RecipeResponse patch(Long userId, Long recipeId, RecipePatchRequest req) {
        try {
            return tx.patch(userId, recipeId, req);
        } catch (OptimisticLockingFailureException e) {
            throw new VersionConflictException("다른 곳에서 먼저 수정됐습니다. lockVersion이 일치하지 않습니다.");
        }
    }

    public void delete(Long userId, Long recipeId) {
        tx.delete(userId, recipeId);
    }

    public RecipeDetailResponse confirm(Long userId, Long recipeId) {
        tx.checkConfirmable(userId, recipeId);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return tx.confirm(userId, recipeId);
            } catch (OptimisticLockingFailureException | PessimisticLockingFailureException
                     | DataIntegrityViolationException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new VersionCreateConflictException(
                            "버전 확정 중 경합이 반복되어 실패했습니다. 잠시 후 다시 시도해 주세요.");
                }
            }
        }
        throw new VersionCreateConflictException("버전 확정 중 경합이 반복되어 실패했습니다.");
    }

    public List<VersionSummary> listVersions(Long userId, Long recipeId) {
        return tx.listVersions(userId, recipeId);
    }

    public VersionDetail getVersion(Long userId, Long recipeId, Integer versionNo) {
        return tx.getVersion(userId, recipeId, versionNo);
    }

    public RecipeDetailResponse saveDraft(Long userId, Long recipeId, RecipeDraftUpsertRequest req) {
        // 사전 검사: DRAFT가 아니거나 요청 lockVersion이 낡았으면 재시도 없이 즉시 실패한다.
        tx.checkDraftUpdatable(userId, recipeId, req.lockVersion());
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return tx.saveDraft(userId, recipeId, req);
            } catch (OptimisticLockingFailureException | PessimisticLockingFailureException
                     | DataIntegrityViolationException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new VersionCreateConflictException(
                            "초안 저장 중 경합이 반복되어 실패했습니다. 잠시 후 다시 시도해 주세요.");
                }
            }
        }
        throw new VersionCreateConflictException("초안 저장 중 경합이 반복되어 실패했습니다.");
    }

    public RecipeDetailResponse createVersion(Long userId, Long recipeId, RecipeVersionCreateRequest req) {
        // 사전 검사: READY가 아니거나 요청 lockVersion이 낡았으면 재시도 없이 즉시 실패한다.
        tx.checkVersionCreatable(userId, recipeId, req.lockVersion());
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return tx.createVersion(userId, recipeId, req);
            } catch (OptimisticLockingFailureException | PessimisticLockingFailureException
                     | DataIntegrityViolationException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new VersionCreateConflictException(
                            "버전 생성 중 경합이 반복되어 실패했습니다. 잠시 후 다시 시도해 주세요.");
                }
            }
        }
        throw new VersionCreateConflictException("버전 생성 중 경합이 반복되어 실패했습니다.");
    }
}
