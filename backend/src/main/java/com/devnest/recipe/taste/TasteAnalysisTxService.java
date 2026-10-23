package com.devnest.recipe.taste;

import com.devnest.recipe.auth.UserRepository;
import com.devnest.recipe.common.ApiException;
import com.devnest.recipe.common.NotFoundException;
import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.cooking.CookingLog;
import com.devnest.recipe.cooking.CookingLogIngredient;
import com.devnest.recipe.cooking.CookingLogIngredientRepository;
import com.devnest.recipe.cooking.CookingLogRepository;
import com.devnest.recipe.cooking.CookingLogTxService;
import com.devnest.recipe.recipe.RecipeIngredient;
import com.devnest.recipe.recipe.RecipeIngredientRepository;
import com.devnest.recipe.taste.AnalysisDtos.AnalysisResponse;
import com.devnest.recipe.taste.AnalysisDtos.ChangedIngredientDetail;
import com.devnest.recipe.taste.AnalysisDtos.FeedbackResponse;
import com.devnest.recipe.taste.AnalysisDtos.SnapshotSummaryItem;
import com.devnest.recipe.taste.AnalysisDtos.TasteRatioDetail;
import com.devnest.recipe.taste.AnalysisDtos.TasteScoreDetail;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TasteAnalysis 도메인의 트랜잭션 경계 빈: 분석 조회·스냅샷 이력·피드백의 응답 조립을 담당한다.
 *
 * 조회 원칙 (상세 설계 2단계 11쪽):
 * - 저장된 스냅샷이 정본이다. 정규화 스냅샷은 저장 점수로 응답을 구성한다.
 * - 차단 스냅샷은 점수가 저장돼 있지 않으므로, tasteRatios·changedIngredients·변화 표기는
 *   기록에 현재 저장된 재료의 재계산(CookingLogTxService.recomputeForRestore)으로 복원한다.
 *   복원은 점수를 만들지 않는다 (tastes의 점수는 null 유지가 명세).
 * - 변화 표기(증감률·notation)는 화면에 보이는 점수와 같은 기준(정규화 점수)으로 계산한다.
 *   차단 시에는 재계산의 원합산 기준으로 계산한다 (점수가 없어 비율적 변화만 의미가 있다).
 */
@Service
public class TasteAnalysisTxService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final CookingLogRepository logRepository;
    private final CookingLogIngredientRepository logIngredientRepository;
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final AnalysisSnapshotRepository snapshotRepository;
    private final AnalysisSnapshotTasteRepository snapshotTasteRepository;
    private final AnalysisFeedbackRepository feedbackRepository;
    private final UserRepository userRepository;
    private final CookingLogTxService cookingLogTxService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public TasteAnalysisTxService(CookingLogRepository logRepository,
                                  CookingLogIngredientRepository logIngredientRepository,
                                  RecipeIngredientRepository recipeIngredientRepository,
                                  AnalysisSnapshotRepository snapshotRepository,
                                  AnalysisSnapshotTasteRepository snapshotTasteRepository,
                                  AnalysisFeedbackRepository feedbackRepository,
                                  UserRepository userRepository,
                                  CookingLogTxService cookingLogTxService) {
        this.logRepository = logRepository;
        this.logIngredientRepository = logIngredientRepository;
        this.recipeIngredientRepository = recipeIngredientRepository;
        this.snapshotRepository = snapshotRepository;
        this.snapshotTasteRepository = snapshotTasteRepository;
        this.feedbackRepository = feedbackRepository;
        this.userRepository = userRepository;
        this.cookingLogTxService = cookingLogTxService;
    }

    // ---------- 분석 조회 ----------

    @Transactional(readOnly = true)
    public AnalysisResponse getLatestAnalysis(Long userId, Long logId) {
        CookingLog log = requireOwnedLog(userId, logId);
        Long snapshotId = log.getLatestSnapshotId();
        if (snapshotId == null) {
            throw new NotFoundException("분석 스냅샷이 없습니다. id=" + logId);
        }
        AnalysisSnapshot snapshot = snapshotRepository.findById(snapshotId)
                .orElseThrow(() -> new NotFoundException("분석 스냅샷을 찾을 수 없습니다. id=" + snapshotId));
        return buildResponse(userId, log, snapshot, true);
    }

    // ---------- 스냅샷 이력 ----------

    @Transactional(readOnly = true)
    public List<SnapshotSummaryItem> listSnapshots(Long userId, Long logId) {
        CookingLog log = requireOwnedLog(userId, logId);
        Long latestId = log.getLatestSnapshotId();
        return snapshotRepository.findByCookingLog_IdOrderByIdAsc(logId).stream()
                .map(s -> new SnapshotSummaryItem(s.getId(), s.getId().equals(latestId),
                        s.getNormalized(), s.getBlockReason(), s.getCoefficientSetVersion(),
                        s.getConversionVersion(), s.getFormulaVersion(), s.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public AnalysisResponse getSnapshot(Long userId, Long logId, Long snapshotId) {
        CookingLog log = requireOwnedLog(userId, logId);
        AnalysisSnapshot snapshot = snapshotRepository.findById(snapshotId)
                .orElseThrow(() -> new NotFoundException("분석 스냅샷을 찾을 수 없습니다. id=" + snapshotId));
        // 복합 FK와 같은 규칙: 다른 기록의 스냅샷은 존재를 드러내지 않고 404.
        if (!logId.equals(snapshot.getCookingLog().getId())) {
            throw new NotFoundException("분석 스냅샷을 찾을 수 없습니다. id=" + snapshotId);
        }
        return buildResponse(userId, log, snapshot, snapshotId.equals(log.getLatestSnapshotId()));
    }

    // ---------- 분석 피드백 ----------

    /**
     * 최신 스냅샷에 대한 helpful 피드백 upsert (스냅샷당 1건, 스냅샷 본체는 불변).
     * 엔드포인트 형태는 명세에 없어 PATCH /cooking-logs/{logId}/analysis/feedback 으로 최소 설계했다.
     */
    @Transactional
    public FeedbackResponse saveFeedback(Long userId, Long logId, Boolean helpful) {
        CookingLog log = requireOwnedLog(userId, logId);
        if (helpful == null) {
            throw new ValidationFailedException("helpful", "helpful is required");
        }
        Long snapshotId = log.getLatestSnapshotId();
        if (snapshotId == null) {
            throw new NotFoundException("분석 스냅샷이 없어 피드백을 저장할 수 없습니다. id=" + logId);
        }
        AnalysisSnapshot snapshot = snapshotRepository.findById(snapshotId)
                .orElseThrow(() -> new NotFoundException("분석 스냅샷을 찾을 수 없습니다. id=" + snapshotId));
        AnalysisFeedback feedback = feedbackRepository.findByAnalysisSnapshot_Id(snapshotId)
                .orElseGet(() -> new AnalysisFeedback(snapshot, helpful));
        feedback.setHelpful(helpful);
        feedback = feedbackRepository.saveAndFlush(feedback);
        return new FeedbackResponse(logId, snapshotId, feedback.getHelpful(),
                feedback.getCreatedAt(), feedback.getUpdatedAt());
    }

    // ---------- 응답 조립 ----------

    private AnalysisResponse buildResponse(Long userId, CookingLog log, AnalysisSnapshot snapshot,
                                           boolean latest) {
        List<AnalysisSnapshotTaste> rows =
                snapshotTasteRepository.findBySnapshot_IdOrderByIdAsc(snapshot.getId());
        boolean normalized = Boolean.TRUE.equals(snapshot.getNormalized());

        AnalysisResult restored = null;
        if (!normalized) {
            // 차단 스냅샷: 점수 대신 비율·변경·표기를 현재 저장 재료의 재계산으로 복원한다.
            restored = cookingLogTxService.recomputeForRestore(userId, log.getId());
        }

        List<TasteScoreDetail> tastes = new ArrayList<>();
        for (AnalysisSnapshotTaste row : rows) {
            if (normalized) {
                TasteScore described = describe(row.getBaseScore(), row.getActualScore());
                tastes.add(new TasteScoreDetail(row.getTaste(),
                        display1(row.getBaseScore()), display1(row.getActualScore()),
                        described.changeRatePercent(), described.notation().name(),
                        described.displayNotation()));
            } else {
                TasteScore score = restored != null
                        ? restored.score(Taste.valueOf(row.getTaste())) : null;
                tastes.add(new TasteScoreDetail(row.getTaste(), null, null,
                        score != null ? score.changeRatePercent() : null,
                        score != null ? score.notation().name() : ChangeNotation.UNCHANGED_ZERO.name(),
                        score != null ? score.displayNotation() : "변화 없음"));
            }
        }

        List<TasteRatioDetail> ratios = new ArrayList<>();
        if (normalized) {
            BigDecimal baseRatio = ratioFromRows(rows, true);
            BigDecimal actualRatio = ratioFromRows(rows, false);
            if (baseRatio != null || actualRatio != null) {
                ratios.add(new TasteRatioDetail("SWEET:SALTY",
                        display1(baseRatio), display1(actualRatio)));
            }
        } else if (restored != null
                && (restored.sweetSaltyRatioBase() != null || restored.sweetSaltyRatioActual() != null)) {
            ratios.add(new TasteRatioDetail("SWEET:SALTY",
                    display1(restored.sweetSaltyRatioBase()), display1(restored.sweetSaltyRatioActual())));
        }

        return new AnalysisResponse(snapshot.getId(), log.getId(), latest,
                snapshot.getNormalized(), snapshot.getBlockReason(), tastes, ratios,
                buildChangedIngredients(log),
                snapshot.getCoefficientSetVersion(), snapshot.getConversionVersion(),
                snapshot.getFormulaVersion(), parseExcluded(snapshot.getExcludedIngredients()),
                snapshot.getCreatedAt());
    }

    /** 정규화 점수 쌍으로 변화 표기를 만든다 (TasteAnalysisService와 같은 규칙, 기준만 정규화 점수). */
    private TasteScore describe(BigDecimal base, BigDecimal actual) {
        ChangeNotation notation;
        boolean baseZero = base == null || base.signum() == 0;
        boolean actualZero = actual == null || actual.signum() == 0;
        if (baseZero && actualZero) {
            notation = ChangeNotation.UNCHANGED_ZERO;
        } else if (baseZero) {
            notation = ChangeNotation.ADDED;
        } else if (actualZero) {
            notation = ChangeNotation.VANISHED;
        } else {
            notation = ChangeNotation.RATE;
        }
        Integer rate = null;
        if (notation == ChangeNotation.RATE) {
            rate = actual.subtract(base).multiply(HUNDRED)
                    .divide(base, 0, RoundingMode.HALF_UP).intValueExact();
        }
        BigDecimal b = base != null ? base : BigDecimal.ZERO;
        BigDecimal a = actual != null ? actual : BigDecimal.ZERO;
        return new TasteScore(b, a, b, a, rate, notation);
    }

    /** 저장된 정규화 점수에서 단:짠 비율을 복원한다 (같은 분모로 나눈 값이라 원합산 비율과 같다). */
    private BigDecimal ratioFromRows(List<AnalysisSnapshotTaste> rows, boolean baseSide) {
        BigDecimal sweet = null;
        BigDecimal salty = null;
        for (AnalysisSnapshotTaste row : rows) {
            if ("SWEET".equals(row.getTaste())) {
                sweet = baseSide ? row.getBaseScore() : row.getActualScore();
            }
            if ("SALTY".equals(row.getTaste())) {
                salty = baseSide ? row.getBaseScore() : row.getActualScore();
            }
        }
        if (sweet == null || salty == null || salty.signum() == 0) {
            return null;
        }
        return sweet.divide(salty, 10, RoundingMode.HALF_UP);
    }

    /** 기준 버전 재료 vs 실제 재료 대조 (조미료만, "2 TBSP" 표기). CookingLog 요약과 같은 규칙. */
    private List<ChangedIngredientDetail> buildChangedIngredients(CookingLog log) {
        List<RecipeIngredient> baseRows = recipeIngredientRepository
                .findByRecipeVersion_IdOrderBySortOrderAscIdAsc(log.getRecipeVersionId());
        List<CookingLogIngredient> actualRows =
                logIngredientRepository.findByCookingLog_IdOrderBySortOrderAscIdAsc(log.getId());
        Map<String, String> baseQty = new LinkedHashMap<>();
        baseRows.stream()
                .filter(r -> r.getIngredient() != null && Boolean.TRUE.equals(r.getIngredient().getSeasoning()))
                .forEach(r -> baseQty.put(r.getIngredient().getName(),
                        qtyText(r.getQuantity(), r.getUnit())));
        Map<String, String> actualQty = new LinkedHashMap<>();
        actualRows.stream()
                .filter(r -> r.getIngredient() != null && Boolean.TRUE.equals(r.getIngredient().getSeasoning()))
                .forEach(r -> actualQty.put(r.getIngredient().getName(),
                        qtyText(r.getQuantity(), r.getUnit())));

        List<ChangedIngredientDetail> changed = new ArrayList<>();
        for (Map.Entry<String, String> e : baseQty.entrySet()) {
            String actual = actualQty.get(e.getKey());
            if (actual == null || !actual.equals(e.getValue())) {
                changed.add(new ChangedIngredientDetail(e.getKey(), e.getValue(), actual));
            }
        }
        for (Map.Entry<String, String> e : actualQty.entrySet()) {
            if (!baseQty.containsKey(e.getKey())) {
                changed.add(new ChangedIngredientDetail(e.getKey(), null, e.getValue()));
            }
        }
        return changed;
    }

    private static String qtyText(BigDecimal quantity, String unit) {
        return quantity.stripTrailingZeros().toPlainString() + " " + unit;
    }

    private List<String> parseExcluded(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 결정 1 표시 규칙: 점수·비율은 소수 1자리로만 반올림해 보여준다. */
    private static BigDecimal display1(BigDecimal value) {
        return value != null ? value.setScale(1, RoundingMode.HALF_UP) : null;
    }

    // ---------- 공통 검증 ----------

    private void requireUser(Long userId) {
        userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "인증된 사용자를 찾을 수 없습니다."));
    }

    /** 소유자 검증 + 존재 은닉: 타인 소유·삭제됨·없음은 전부 404 (CookingLog와 같은 규칙). */
    private CookingLog requireOwnedLog(Long userId, Long logId) {
        requireUser(userId);
        CookingLog log = logRepository.findByIdAndDeletedAtIsNull(logId)
                .orElseThrow(() -> new NotFoundException("조리 기록을 찾을 수 없습니다. id=" + logId));
        if (!userId.equals(log.getOwnerId())) {
            throw new NotFoundException("조리 기록을 찾을 수 없습니다. id=" + logId);
        }
        return log;
    }
}
