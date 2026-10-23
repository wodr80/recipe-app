package com.devnest.recipe.taste;

import com.devnest.recipe.common.VersionConflictException;
import com.devnest.recipe.cooking.CookingLogTxService;
import com.devnest.recipe.taste.AnalysisDtos.AnalysisResponse;
import com.devnest.recipe.taste.AnalysisDtos.FeedbackResponse;
import com.devnest.recipe.taste.AnalysisDtos.SnapshotSummaryItem;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * TasteAnalysis 도메인 오케스트레이터 (트랜잭션 없음).
 * 계산 전담인 TasteAnalysisService와 이름이 겹치지 않게 API 경계 전용 이름을 쓴다.
 * 재분석의 동시 경합은 CookingLog 낙관적 락 예외를 409 VERSION_CONFLICT로 변환해 답한다 (결정 4).
 */
@Service
public class AnalysisApiService {

    private final TasteAnalysisTxService tx;
    private final CookingLogTxService cookingLogTxService;

    public AnalysisApiService(TasteAnalysisTxService tx, CookingLogTxService cookingLogTxService) {
        this.tx = tx;
        this.cookingLogTxService = cookingLogTxService;
    }

    public AnalysisResponse getLatestAnalysis(Long userId, Long logId) {
        return tx.getLatestAnalysis(userId, logId);
    }

    /**
     * 재분석 후 응답은 방금 교체된 최신 스냅샷 기준 분석 조회와 같다.
     * 동시 재분석 경합은 두 형태로 나타난다: CookingLog 낙관적 락 실패, 그리고 두 트랜잭션이
     * 스냅샷 INSERT(FK 공유 락) 후 CookingLog UPDATE(배타 락)에서 맞물리는 교착 상태 패배.
     * 둘 다 "동시에 같은 기록이 수정됨"이므로 409 VERSION_CONFLICT로 답한다 (결정 4).
     */
    public AnalysisResponse reanalyze(Long userId, Long logId) {
        try {
            cookingLogTxService.reanalyzeOwnedLog(userId, logId);
        } catch (OptimisticLockingFailureException | CannotAcquireLockException e) {
            throw new VersionConflictException(
                    "동시에 재분석이 실행됐습니다. 최신 결과를 다시 불러오세요.");
        }
        return tx.getLatestAnalysis(userId, logId);
    }

    public List<SnapshotSummaryItem> listSnapshots(Long userId, Long logId) {
        return tx.listSnapshots(userId, logId);
    }

    public AnalysisResponse getSnapshot(Long userId, Long logId, Long snapshotId) {
        return tx.getSnapshot(userId, logId, snapshotId);
    }

    public FeedbackResponse saveFeedback(Long userId, Long logId, Boolean helpful) {
        return tx.saveFeedback(userId, logId, helpful);
    }
}
