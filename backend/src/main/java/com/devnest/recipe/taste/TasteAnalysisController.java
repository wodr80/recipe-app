package com.devnest.recipe.taste;

import com.devnest.recipe.auth.CurrentUserProvider;
import com.devnest.recipe.taste.AnalysisDtos.AnalysisResponse;
import com.devnest.recipe.taste.AnalysisDtos.FeedbackRequest;
import com.devnest.recipe.taste.AnalysisDtos.FeedbackResponse;
import com.devnest.recipe.taste.AnalysisDtos.SnapshotSummaryItem;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 맛 분석 API (상세 설계 2단계 11쪽).
 * 분석 차단은 오류가 아니므로 조회·재분석 모두 200으로 답한다.
 * 피드백 엔드포인트(PATCH .../analysis/feedback)는 명세에 없어 이번 단계에서 최소 설계한 것이다.
 */
@RestController
@RequestMapping("/api/v1/cooking-logs/{logId}")
public class TasteAnalysisController {

    private final AnalysisApiService service;
    private final CurrentUserProvider currentUser;

    public TasteAnalysisController(AnalysisApiService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 최신 스냅샷 기준 분석 결과 조회. */
    @GetMapping("/analysis")
    public AnalysisResponse getLatestAnalysis(@PathVariable Long logId) {
        return service.getLatestAnalysis(currentUser.currentUserId(), logId);
    }

    /** 현재 ACTIVE 계수 세트와 최신 환산으로 재분석. 새 스냅샷 INSERT + 포인터 교체. */
    @PostMapping("/reanalyze")
    public AnalysisResponse reanalyze(@PathVariable Long logId) {
        return service.reanalyze(currentUser.currentUserId(), logId);
    }

    /** 이 기록의 스냅샷 이력 목록 (append-only, 생성 순). */
    @GetMapping("/snapshots")
    public List<SnapshotSummaryItem> listSnapshots(@PathVariable Long logId) {
        return service.listSnapshots(currentUser.currentUserId(), logId);
    }

    /** 스냅샷 상세. 다른 기록의 스냅샷이면 404. */
    @GetMapping("/snapshots/{snapshotId}")
    public AnalysisResponse getSnapshot(@PathVariable Long logId, @PathVariable Long snapshotId) {
        return service.getSnapshot(currentUser.currentUserId(), logId, snapshotId);
    }

    /** 최신 스냅샷에 대한 helpful 피드백 저장 (스냅샷당 1건, upsert). */
    @PatchMapping("/analysis/feedback")
    public FeedbackResponse saveFeedback(@PathVariable Long logId, @RequestBody FeedbackRequest req) {
        return service.saveFeedback(currentUser.currentUserId(), logId,
                req != null ? req.helpful() : null);
    }
}
