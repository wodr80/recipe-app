package com.devnest.recipe.my;

import com.devnest.recipe.auth.RefreshTokenRepository;
import com.devnest.recipe.auth.User;
import com.devnest.recipe.auth.UserIdentityRepository;
import com.devnest.recipe.auth.UserRepository;
import com.devnest.recipe.common.ApiException;
import com.devnest.recipe.common.NotFoundException;
import com.devnest.recipe.cooking.CookingLogRepository;
import com.devnest.recipe.my.MeDtos.DeleteRequestResponse;
import com.devnest.recipe.my.MeDtos.MeResponse;
import com.devnest.recipe.my.MeDtos.SummaryResponse;
import com.devnest.recipe.recipe.RecipeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * My/계정 도메인 (상세 설계 2단계 13쪽).
 * 계정 삭제 요청: status를 DELETED로 바꾸고 토큰을 전부 무효화하며, 레시피·기록은 소프트 삭제한다.
 * 물리 삭제 절차와 보존 기간은 미확정이라 이 API는 물리 삭제를 수행하지 않는다.
 */
@Service
public class MeService {

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RecipeRepository recipeRepository;
    private final CookingLogRepository cookingLogRepository;

    public MeService(UserRepository userRepository,
                     UserIdentityRepository identityRepository,
                     RefreshTokenRepository refreshTokenRepository,
                     RecipeRepository recipeRepository,
                     CookingLogRepository cookingLogRepository) {
        this.userRepository = userRepository;
        this.identityRepository = identityRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.recipeRepository = recipeRepository;
        this.cookingLogRepository = cookingLogRepository;
    }

    @Transactional(readOnly = true)
    public MeResponse getMe(Long userId) {
        User user = loadUser(userId);
        String email = identityRepository.findByUser_IdAndProvider(userId, "LOCAL")
                .map(i -> i.getProviderSubject())
                .orElse(null);
        return new MeResponse(user.getId(), user.getDisplayName(), email, user.getCreatedAt());
    }

    @Transactional
    public MeResponse updateMe(Long userId, String displayName) {
        User user = loadUser(userId);
        user.setDisplayName(displayName.trim());
        userRepository.save(user);
        return getMe(userId);
    }

    @Transactional(readOnly = true)
    public SummaryResponse summary(Long userId) {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String status : new String[] {"URL_ONLY", "DRAFT", "READY"}) {
            byStatus.put(status, recipeRepository
                    .countByOwner_IdAndStatusAndDeletedAtIsNull(userId, status));
        }
        return new SummaryResponse(
                recipeRepository.countByOwner_IdAndDeletedAtIsNull(userId),
                cookingLogRepository.countByOwner_IdAndDeletedAtIsNull(userId),
                byStatus);
    }

    /** 계정 삭제 요청 접수: 상태 전이 + 토큰 전부 무효화 + 본인 데이터 소프트 삭제까지가 범위다. */
    @Transactional
    public DeleteRequestResponse deleteRequest(Long userId) {
        User user = loadUser(userId);
        LocalDateTime now = LocalDateTime.now();
        user.setStatus("DELETED");
        user.setDeletedAt(now);
        userRepository.save(user);
        refreshTokenRepository.revokeAllActiveByUserId(userId, now);
        recipeRepository.softDeleteAllByOwnerId(userId, now);
        cookingLogRepository.softDeleteAllByOwnerId(userId, now);
        return new DeleteRequestResponse("DELETED");
    }

    /** 내보내기는 예약 엔드포인트: 형식·범위가 미확정이라 MVP에서는 501로 답한다(13쪽). */
    public void export() {
        throw new ApiException(HttpStatus.NOT_IMPLEMENTED, "NOT_IMPLEMENTED",
                "데이터 내보내기는 아직 제공되지 않습니다.");
    }

    private User loadUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("사용자를 찾을 수 없습니다."));
    }
}
