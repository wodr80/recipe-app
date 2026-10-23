package com.devnest.recipe.taste;

import org.springframework.stereotype.Service;

/**
 * 빈 껍데기 (스켈레톤). 책임: TasteAnalysisService의 계산 결과를 AnalysisSnapshot으로 저장하고
 * CookingLog.latest_snapshot_id 포인터를 교체한다 (결정 4: 스냅샷은 append-only, 기존 행 수정/삭제 금지).
 * 계산 자체는 하지 않는다.
 */
@Service
public class AnalysisSnapshotService {
    // TODO: 상세 설계 2단계 API 명세 확정 후 구현
}
