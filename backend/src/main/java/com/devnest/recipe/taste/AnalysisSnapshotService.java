package com.devnest.recipe.taste;

import com.devnest.recipe.cooking.CookingLog;
import com.devnest.recipe.cooking.CookingLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * TasteAnalysisService의 계산 결과를 AnalysisSnapshot으로 저장하고
 * CookingLog.latest_snapshot_id 포인터를 교체한다 (결정 4: 스냅샷은 append-only, 기존 행 수정/삭제 금지).
 * 계산 자체는 하지 않는다.
 *
 * taste 행 저장 규칙: 정규화 점수(baseNormalized/actualNormalized)를 저장하고, 차단 시 null이다
 * (상세 설계 2단계 11쪽). 원합산이 양쪽 모두 0인 맛은 분석에 등장하지 않은 맛으로 보고 행을 만들지 않는다
 * (평가 칩의 '등장한 맛' 판정 근거가 된다).
 */
@Service
public class AnalysisSnapshotService {

    /** 1단계 문서에 근거 표기된 초기 수식 버전. */
    public static final String FORMULA_VERSION = "1.0";

    private final AnalysisSnapshotRepository snapshotRepository;
    private final AnalysisSnapshotTasteRepository tasteRepository;
    private final CookingLogRepository cookingLogRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AnalysisSnapshotService(AnalysisSnapshotRepository snapshotRepository,
                                   AnalysisSnapshotTasteRepository tasteRepository,
                                   CookingLogRepository cookingLogRepository) {
        this.snapshotRepository = snapshotRepository;
        this.tasteRepository = tasteRepository;
        this.cookingLogRepository = cookingLogRepository;
    }

    @Transactional
    public AnalysisSnapshot storeAndPoint(CookingLog log, AnalysisResult result,
                                          SideInput base, SideInput actual,
                                          Integer coefficientSetVersion, Integer conversionVersion) {
        AnalysisSnapshot snapshot = new AnalysisSnapshot(
                log,
                coefficientSetVersion,
                conversionVersion,
                FORMULA_VERSION,
                base.denominatorType(),
                base.mainWeightG(),
                actual.mainWeightG(),
                result.normalized(),
                result.blockReason().name(),
                toJsonArray(result.excludedIngredients()));
        snapshot = snapshotRepository.saveAndFlush(snapshot);

        for (Taste taste : Taste.values()) {
            TasteScore score = result.score(taste);
            if (score == null) {
                continue;
            }
            boolean appeared = score.baseRaw() != null && score.baseRaw().signum() != 0
                    || score.actualRaw() != null && score.actualRaw().signum() != 0;
            if (!appeared) {
                continue;
            }
            BigDecimal baseScore = result.normalized() ? score.baseNormalized() : null;
            BigDecimal actualScore = result.normalized() ? score.actualNormalized() : null;
            tasteRepository.saveAndFlush(new AnalysisSnapshotTaste(snapshot, taste.name(), baseScore, actualScore));
        }

        // 결정 4: 포인터 교체는 스칼라 필드 패턴으로, 스냅샷 자체는 append-only.
        log.setLatestSnapshot(snapshot);
        cookingLogRepository.saveAndFlush(log);
        return snapshot;
    }

    private String toJsonArray(java.util.List<String> names) {
        if (names == null || names.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(names);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("excluded_ingredients 직렬화 실패", e);
        }
    }
}
