package com.devnest.recipe.cooking;

import com.devnest.recipe.auth.User;
import com.devnest.recipe.auth.UserRepository;
import com.devnest.recipe.common.ApiException;
import com.devnest.recipe.common.IdempotencyKeyReusedException;
import com.devnest.recipe.common.NotFoundException;
import com.devnest.recipe.common.RecipeNotReadyException;
import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.common.VersionConflictException;
import com.devnest.recipe.cooking.CookingLogDtos.ChangedIngredientDetail;
import com.devnest.recipe.cooking.CookingLogDtos.ConfirmAndCookRequest;
import com.devnest.recipe.cooking.CookingLogDtos.CreateRequest;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationItem;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationRequest;
import com.devnest.recipe.cooking.CookingLogDtos.EvaluationResponse;
import com.devnest.recipe.cooking.CookingLogDtos.LogIngredientDetail;
import com.devnest.recipe.cooking.CookingLogDtos.LogIngredientInput;
import com.devnest.recipe.cooking.CookingLogDtos.LogResponse;
import com.devnest.recipe.cooking.CookingLogDtos.PatchRequest;
import com.devnest.recipe.cooking.CookingLogDtos.SnapshotSummary;
import com.devnest.recipe.cooking.CookingLogDtos.TasteDetail;
import com.devnest.recipe.cooking.CookingLogDtos.TasteRatioDetail;
import com.devnest.recipe.ingredient.IngredientMaster;
import com.devnest.recipe.ingredient.IngredientMasterRepository;
import com.devnest.recipe.ingredient.TasteCoefficientItem;
import com.devnest.recipe.ingredient.TasteCoefficientItemRepository;
import com.devnest.recipe.ingredient.TasteCoefficientSet;
import com.devnest.recipe.ingredient.TasteCoefficientSetRepository;
import com.devnest.recipe.ingredient.UnitConversion;
import com.devnest.recipe.ingredient.UnitConversionRepository;
import com.devnest.recipe.recipe.Recipe;
import com.devnest.recipe.recipe.RecipeIngredient;
import com.devnest.recipe.recipe.RecipeIngredientRepository;
import com.devnest.recipe.recipe.RecipeRepository;
import com.devnest.recipe.recipe.RecipeVersion;
import com.devnest.recipe.recipe.RecipeVersionRepository;
import com.devnest.recipe.recipe.RecipeDtos.PageResponse;
import com.devnest.recipe.taste.AnalysisResult;
import com.devnest.recipe.taste.AnalysisSnapshot;
import com.devnest.recipe.taste.AnalysisSnapshotRepository;
import com.devnest.recipe.taste.AnalysisSnapshotService;
import com.devnest.recipe.taste.AnalysisSnapshotTaste;
import com.devnest.recipe.taste.AnalysisSnapshotTasteRepository;
import com.devnest.recipe.taste.IngredientProfile;
import com.devnest.recipe.taste.SeasoningUse;
import com.devnest.recipe.taste.SideInput;
import com.devnest.recipe.taste.Taste;
import com.devnest.recipe.taste.TasteAnalysisService;
import com.devnest.recipe.taste.Unit;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * CookingLog 도메인의 트랜잭션 경계 빈.
 * 생성 흐름 (상세 설계 2단계 9쪽): 소유자 검증·상태 확인 -> 재료 standard_g 환산 ->
 * 기록·재료 저장 -> TasteAnalysis 실행·스냅샷 저장 + latest_snapshot_id 연결을 한 트랜잭션으로 처리한다.
 * 멱등 (10쪽): (owner, Idempotency-Key)로 최초 기록을 보관하고, 같은 키 재요청은 최초 응답을 반환,
 * 같은 키+다른 본문은 409 IDEMPOTENCY_KEY_REUSED.
 */
@Service
public class CookingLogTxService {

    private final CookingLogRepository logRepository;
    private final CookingLogIngredientRepository logIngredientRepository;
    private final CookingLogEvaluationRepository evaluationRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeVersionRepository versionRepository;
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final IngredientMasterRepository ingredientMasterRepository;
    private final UnitConversionRepository unitConversionRepository;
    private final TasteCoefficientSetRepository coefficientSetRepository;
    private final TasteCoefficientItemRepository coefficientItemRepository;
    private final AnalysisSnapshotRepository snapshotRepository;
    private final AnalysisSnapshotTasteRepository snapshotTasteRepository;
    private final UserRepository userRepository;
    private final TasteAnalysisService tasteAnalysisService;
    private final AnalysisSnapshotService analysisSnapshotService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public CookingLogTxService(CookingLogRepository logRepository,
                               CookingLogIngredientRepository logIngredientRepository,
                               CookingLogEvaluationRepository evaluationRepository,
                               RecipeRepository recipeRepository,
                               RecipeVersionRepository versionRepository,
                               RecipeIngredientRepository recipeIngredientRepository,
                               IngredientMasterRepository ingredientMasterRepository,
                               UnitConversionRepository unitConversionRepository,
                               TasteCoefficientSetRepository coefficientSetRepository,
                               TasteCoefficientItemRepository coefficientItemRepository,
                               AnalysisSnapshotRepository snapshotRepository,
                               AnalysisSnapshotTasteRepository snapshotTasteRepository,
                               UserRepository userRepository,
                               TasteAnalysisService tasteAnalysisService,
                               AnalysisSnapshotService analysisSnapshotService) {
        this.logRepository = logRepository;
        this.logIngredientRepository = logIngredientRepository;
        this.evaluationRepository = evaluationRepository;
        this.recipeRepository = recipeRepository;
        this.versionRepository = versionRepository;
        this.recipeIngredientRepository = recipeIngredientRepository;
        this.ingredientMasterRepository = ingredientMasterRepository;
        this.unitConversionRepository = unitConversionRepository;
        this.coefficientSetRepository = coefficientSetRepository;
        this.coefficientItemRepository = coefficientItemRepository;
        this.snapshotRepository = snapshotRepository;
        this.snapshotTasteRepository = snapshotTasteRepository;
        this.userRepository = userRepository;
        this.tasteAnalysisService = tasteAnalysisService;
        this.analysisSnapshotService = analysisSnapshotService;
    }

    // ---------- 멱등 ----------

    /** 본문 정규화 문자열의 SHA-256. 같은 키+다른 본문 판정에 쓴다. */
    public static String requestHash(String flow, Long recipeId, Long recipeVersionId,
                                     LocalDateTime cookedAt, BigDecimal mainWeightGActual,
                                     List<LogIngredientInput> ingredients, String memo) {
        StringBuilder sb = new StringBuilder();
        sb.append(flow).append('|').append(recipeId).append('|').append(recipeVersionId)
                .append('|').append(cookedAt).append('|')
                .append(mainWeightGActual != null ? mainWeightGActual.stripTrailingZeros().toPlainString() : "")
                .append('|').append(memo != null ? memo : "").append('|');
        if (ingredients != null) {
            List<LogIngredientInput> sorted = new ArrayList<>(ingredients);
            sorted.sort(Comparator
                    .comparing((LogIngredientInput i) -> i.ingredientId() != null ? i.ingredientId() : -1L)
                    .thenComparing(i -> i.sortOrder() != null ? i.sortOrder() : 0));
            for (LogIngredientInput in : sorted) {
                sb.append(in.ingredientId()).append(':')
                        .append(in.quantity() != null ? in.quantity().stripTrailingZeros().toPlainString() : "")
                        .append(':').append(in.unit()).append(':')
                        .append(in.sortOrder() != null ? in.sortOrder() : "").append(';');
            }
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 사용 불가", e);
        }
    }

    /** 멱등 재요청 해석: 같은 키의 기존 기록이 있으면 해시 비교 후 응답을 재구성한다. */
    @Transactional(readOnly = true)
    public Optional<LogResponse> resolveIdempotent(Long userId, String idempotencyKey, String requestHash) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        Optional<CookingLog> found = logRepository.findByOwner_IdAndIdempotencyKey(userId, idempotencyKey);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        CookingLog log = found.get();
        if (log.getDeletedAt() != null) {
            throw new NotFoundException("조리 기록을 찾을 수 없습니다. id=" + log.getId());
        }
        if (!requestHash.equals(log.getRequestHash())) {
            throw new IdempotencyKeyReusedException();
        }
        return Optional.of(buildResponse(log, null));
    }

    // ---------- 생성 ----------

    @Transactional
    public LogResponse create(Long userId, CreateRequest req, String idempotencyKey, String requestHash) {
        User owner = requireUser(userId);
        Optional<LogResponse> existing = resolveIdempotent(userId, idempotencyKey, requestHash);
        if (existing.isPresent()) {
            return existing.get();
        }
        Map<String, Object> errors = new LinkedHashMap<>();
        if (req.recipeId() == null) {
            errors.put("recipeId", "recipeId is required");
        }
        validateLogBody(req.cookedAt(), req.mainWeightGActual(), req.ingredients(), req.memo(), errors);
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }
        Recipe recipe = requireOwnedRecipe(req.recipeId(), userId);
        if (!"READY".equals(recipe.getStatus())) {
            throw new RecipeNotReadyException(recipe.getStatus());
        }
        RecipeVersion version = resolveVersion(recipe, req.recipeVersionId());
        return doCreate(owner, recipe, version, req.cookedAt(), req.mainWeightGActual(),
                req.ingredients(), req.memo(), idempotencyKey, requestHash);
    }

    /** confirm-and-cook의 후반부: 확정까지 끝난 레시피의 현재 버전으로 기록을 만든다. */
    @Transactional
    public LogResponse createAfterConfirm(Long userId, Long recipeId, ConfirmAndCookRequest req,
                                          String idempotencyKey, String requestHash) {
        User owner = requireUser(userId);
        Optional<LogResponse> existing = resolveIdempotent(userId, idempotencyKey, requestHash);
        if (existing.isPresent()) {
            return existing.get();
        }
        Map<String, Object> errors = new LinkedHashMap<>();
        validateLogBody(req.cookedAt(), req.mainWeightGActual(), req.ingredients(), req.memo(), errors);
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        if (!"READY".equals(recipe.getStatus())) {
            throw new RecipeNotReadyException(recipe.getStatus());
        }
        RecipeVersion version = resolveVersion(recipe, null);
        return doCreate(owner, recipe, version, req.cookedAt(), req.mainWeightGActual(),
                req.ingredients(), req.memo(), idempotencyKey, requestHash);
    }

    /** confirm-and-cook 사전 상태 확인 (읽기 전용, 존재 은닉 포함). */
    @Transactional(readOnly = true)
    public String checkRecipeStatus(Long userId, Long recipeId) {
        requireUser(userId);
        return requireOwnedRecipe(recipeId, userId).getStatus();
    }

    private LogResponse doCreate(User owner, Recipe recipe, RecipeVersion version,
                                 LocalDateTime cookedAt, BigDecimal mainWeightGActual,
                                 List<LogIngredientInput> ingredients, String memo,
                                 String idempotencyKey, String requestHash) {
        CookingLog log = new CookingLog(owner, version,
                cookedAt != null ? cookedAt : LocalDateTime.now(), mainWeightGActual, memo);
        log.setIdempotencyKey(idempotencyKey);
        log.setRequestHash(requestHash);
        log = logRepository.saveAndFlush(log);

        saveLogIngredients(log, ingredients);
        AnalysisOutcome outcome = analyzeAndSnap(log, version);
        return buildResponse(log, outcome.result());
    }

    // ---------- 조회 ----------

    @Transactional(readOnly = true)
    public LogResponse getDetail(Long userId, Long logId) {
        requireUser(userId);
        return buildResponse(requireOwnedLog(logId, userId), null);
    }

    @Transactional(readOnly = true)
    public PageResponse<LogResponse> listMine(Long userId, Long recipeId, Pageable pageable) {
        requireUser(userId);
        Page<CookingLog> page = recipeId != null
                ? logRepository.findByOwner_IdAndRecipeIdAndDeletedAtIsNull(userId, recipeId, pageable)
                : logRepository.findByOwner_IdAndDeletedAtIsNull(userId, pageable);
        return toPage(page);
    }

    @Transactional(readOnly = true)
    public PageResponse<LogResponse> listByRecipe(Long userId, Long recipeId, Pageable pageable) {
        requireUser(userId);
        requireOwnedRecipe(recipeId, userId);
        return toPage(logRepository.findByOwner_IdAndRecipeIdAndDeletedAtIsNull(userId, recipeId, pageable));
    }

    private PageResponse<LogResponse> toPage(Page<CookingLog> page) {
        List<LogResponse> content = page.getContent().stream().map(l -> buildResponse(l, null)).toList();
        return new PageResponse<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    // ---------- 수정·삭제 ----------

    @Transactional
    public LogResponse patch(Long userId, Long logId, PatchRequest req) {
        requireUser(userId);
        if (req.lockVersion() == null) {
            throw new ValidationFailedException("lockVersion", "lockVersion is required");
        }
        CookingLog log = requireOwnedLog(logId, userId);
        if (!req.lockVersion().equals(log.getLockVersion())) {
            throw new VersionConflictException("다른 곳에서 먼저 수정됐습니다. lockVersion이 일치하지 않습니다.");
        }
        Map<String, Object> errors = new LinkedHashMap<>();
        if (req.memo() != null && req.memo().length() > 1000) {
            errors.put("memo", "memo must be at most 1000 characters");
        }
        if (req.mainWeightGActual() != null && req.mainWeightGActual().signum() < 0) {
            errors.put("mainWeightGActual", "mainWeightGActual must be >= 0");
        }
        validateIngredients(req.ingredients(), errors);
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }

        boolean needsReanalysis = false;
        if (req.memo() != null) {
            log.setMemo(req.memo());
        }
        if (req.cookedAt() != null) {
            log.setCookedAt(req.cookedAt());
        }
        if (req.mainWeightGActual() != null
                && (log.getMainWeightGActual() == null
                || log.getMainWeightGActual().compareTo(req.mainWeightGActual()) != 0)) {
            log.setMainWeightGActual(req.mainWeightGActual());
            needsReanalysis = true;
        }
        if (req.ingredients() != null) {
            logIngredientRepository.deleteByCookingLog_Id(log.getId());
            logIngredientRepository.flush();
            saveLogIngredients(log, req.ingredients());
            needsReanalysis = true;
        }
        logRepository.saveAndFlush(log);

        AnalysisResult fresh = null;
        if (needsReanalysis) {
            RecipeVersion version = versionRepository.findById(log.getRecipeVersionId())
                    .orElseThrow(() -> new NotFoundException("기준 버전을 찾을 수 없습니다."));
            fresh = analyzeAndSnap(log, version).result();
        }
        return buildResponse(log, fresh);
    }

    @Transactional
    public void delete(Long userId, Long logId) {
        requireUser(userId);
        CookingLog log = requireOwnedLog(logId, userId);
        // 소프트 삭제. 스냅샷은 물리 삭제하지 않고 기록과 함께 조회에서 제외되는 것으로 비활성화한다
        // (analysis_snapshot에는 deleted_at 컬럼이 없다 - 상세 설계 2단계 9쪽 '함께 비활성화'의 구현 해석).
        log.setDeletedAt(LocalDateTime.now());
        logRepository.save(log);
    }

    // ---------- 평가 ----------

    @Transactional
    public EvaluationResponse saveEvaluation(Long userId, Long logId, EvaluationRequest req) {
        requireUser(userId);
        CookingLog log = requireOwnedLog(logId, userId);
        Map<String, Object> errors = new LinkedHashMap<>();
        if (req.taste() == null || !CookingLogEvaluation.TASTE_TYPES.contains(req.taste())) {
            errors.put("taste", "taste must be one of SWEET, SALTY, SOUR, SPICY, UMAMI, BITTER");
        }
        if (req.verdict() == null || !CookingLogEvaluation.RATINGS.contains(req.verdict())) {
            errors.put("verdict", "verdict must be one of WEAKER, SIMILAR, STRONGER");
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }
        // 평가 칩 규칙 (10쪽): 분석에 등장한 맛만 평가할 수 있다. 등장 = 최신 스냅샷의 taste 행.
        Set<String> appeared = new TreeSet<>();
        if (log.getLatestSnapshotId() != null) {
            snapshotTasteRepository.findBySnapshot_IdOrderByIdAsc(log.getLatestSnapshotId())
                    .forEach(t -> appeared.add(t.getTaste()));
        }
        if (!appeared.contains(req.taste())) {
            throw new ValidationFailedException("taste",
                    "taste did not appear in the analysis: " + req.taste());
        }
        CookingLogEvaluation evaluation = evaluationRepository
                .findByCookingLog_IdAndTasteType(logId, req.taste())
                .orElseGet(() -> new CookingLogEvaluation(log, req.taste(), req.verdict()));
        evaluation.setRating(req.verdict());
        evaluationRepository.saveAndFlush(evaluation);
        // overallNote는 평가 화면의 한 줄 소감으로, 보내면 기록 메모에 반영한다 (10쪽·SC-14 해석).
        if (req.overallNote() != null) {
            if (req.overallNote().length() > 1000) {
                throw new ValidationFailedException("overallNote", "overallNote must be at most 1000 characters");
            }
            log.setMemo(req.overallNote());
            logRepository.saveAndFlush(log);
        }
        List<EvaluationItem> items = evaluationRepository.findByCookingLog_IdOrderByIdAsc(logId).stream()
                .map(e -> new EvaluationItem(e.getTasteType(), e.getRating()))
                .toList();
        return new EvaluationResponse(logId, req.taste(), req.verdict(), items);
    }

    // ---------- TasteAnalysis 도메인에서 쓰는 분석 진입점 ----------

    /**
     * 재분석 (상세 설계 2단계 11쪽): 현재 ACTIVE 계수 세트와 최신 환산으로 다시 계산해
     * 새 스냅샷 INSERT + 포인터 교체를 수행한다. 동시 재분석의 경합은 CookingLog의
     * 낙관적 락(@Version)이 flush/커밋 시점에 OptimisticLockingFailureException으로 드러나며,
     * 호출측(오케스트레이터)이 409 VERSION_CONFLICT로 변환한다 (결정 4).
     */
    @Transactional
    public AnalysisResult reanalyzeOwnedLog(Long userId, Long logId) {
        requireUser(userId);
        CookingLog log = requireOwnedLog(logId, userId);
        RecipeVersion version = versionRepository.findById(log.getRecipeVersionId())
                .orElseThrow(() -> new NotFoundException("기준 버전을 찾을 수 없습니다."));
        return analyzeAndSnap(log, version).result();
    }

    /**
     * 차단된 스냅샷의 비율·변경 조미료 복원용 재계산 (저장하지 않는다).
     * 입력은 기록에 현재 저장된 기준 버전 재료와 실제 재료다.
     */
    @Transactional(readOnly = true)
    public AnalysisResult recomputeForRestore(Long userId, Long logId) {
        requireUser(userId);
        CookingLog log = requireOwnedLog(logId, userId);
        RecipeVersion version = versionRepository.findById(log.getRecipeVersionId())
                .orElseThrow(() -> new NotFoundException("기준 버전을 찾을 수 없습니다."));
        return computeAnalysis(log, version).result();
    }

    // ---------- 분석 실행 ----------

    private record AnalysisOutcome(AnalysisResult result, SideInput base, SideInput actual,
                                   Integer coefficientSetVersion, Integer conversionVersion) {
    }

    /** 기준 버전 vs 실제 재료로 분석을 실행하고 스냅샷 저장 + 포인터 교체를 수행한다. */
    private AnalysisOutcome analyzeAndSnap(CookingLog log, RecipeVersion version) {
        AnalysisOutcome outcome = computeAnalysis(log, version);
        analysisSnapshotService.storeAndPoint(log, outcome.result(),
                outcome.base(), outcome.actual(),
                outcome.coefficientSetVersion(), outcome.conversionVersion());
        return outcome;
    }

    /** 기준 버전 vs 실제 재료를 현재 프로파일(ACTIVE 계수·최신 환산)로 계산만 한다. */
    private AnalysisOutcome computeAnalysis(CookingLog log, RecipeVersion version) {
        List<RecipeIngredient> baseRows =
                recipeIngredientRepository.findByRecipeVersion_IdOrderBySortOrderAscIdAsc(version.getId());
        List<CookingLogIngredient> actualRows =
                logIngredientRepository.findByCookingLog_IdOrderBySortOrderAscIdAsc(log.getId());

        Set<Long> ingredientIds = new TreeSet<>();
        baseRows.forEach(r -> {
            if (r.getIngredient() != null) ingredientIds.add(r.getIngredient().getId());
        });
        actualRows.forEach(r -> {
            if (r.getIngredient() != null) ingredientIds.add(r.getIngredient().getId());
        });
        Map<Long, IngredientMaster> masters = new HashMap<>();
        ingredientMasterRepository.findAllById(ingredientIds).forEach(m -> masters.put(m.getId(), m));

        ProfileBundle bundle = buildProfiles(new ArrayList<>(masters.values()));

        SideInput base = SideInput.main100g(version.getMainWeightG(), baseRows.stream()
                .map(r -> new SeasoningUse(nameOf(r.getIngredient()), r.getQuantity(),
                        Unit.valueOf(r.getUnit()), profileOf(bundle, r.getIngredient())))
                .toList());
        SideInput actual = SideInput.main100g(log.getMainWeightGActual(), actualRows.stream()
                .map(r -> new SeasoningUse(nameOf(r.getIngredient()), r.getQuantity(),
                        Unit.valueOf(r.getUnit()), profileOf(bundle, r.getIngredient())))
                .toList());

        AnalysisResult result = tasteAnalysisService.analyze(base, actual);
        return new AnalysisOutcome(result, base, actual,
                bundle.coefficientSetVersion(), bundle.conversionVersion());
    }

    private record ProfileBundle(Map<Long, IngredientProfile> profiles,
                                 Integer coefficientSetVersion,
                                 Integer conversionVersion) {
    }

    private ProfileBundle buildProfiles(List<IngredientMaster> ingredients) {
        TasteCoefficientSet activeSet = coefficientSetRepository
                .findFirstByStatusOrderByVersionNoDesc("ACTIVE").orElse(null);
        List<Long> ids = ingredients.stream().map(IngredientMaster::getId).toList();

        Map<Long, Map<Taste, BigDecimal>> coefficients = new HashMap<>();
        if (activeSet != null && !ids.isEmpty()) {
            for (TasteCoefficientItem item : coefficientItemRepository
                    .findByCoefficientSet_IdAndIngredient_IdIn(activeSet.getId(), ids)) {
                coefficients.computeIfAbsent(item.getIngredient().getId(), k -> new EnumMap<>(Taste.class))
                        .put(Taste.valueOf(item.getTaste()), item.getCoefficientPerTbsp());
            }
        }

        Map<Long, IngredientProfile> profiles = new HashMap<>();
        Integer maxConversion = null;
        for (IngredientMaster ingredient : ingredients) {
            Map<Unit, BigDecimal> grams = new EnumMap<>(Unit.class);
            for (String unitName : UnitConversion.FROM_UNITS) {
                if ("G".equals(unitName) || "KG".equals(unitName)) {
                    continue; // 고정 환산이라 프로파일에 넣지 않는다 (UnitConversionService 계약)
                }
                List<UnitConversion> rows = unitConversionRepository
                        .findLatestByIngredientAndUnit(ingredient.getId(), unitName, PageRequest.of(0, 1));
                if (!rows.isEmpty()) {
                    grams.put(Unit.valueOf(unitName), rows.get(0).getGramsPerUnit());
                    Integer v = rows.get(0).getConversionVersion();
                    maxConversion = maxConversion == null ? v : Math.max(maxConversion, v);
                }
            }
            profiles.put(ingredient.getId(), new IngredientProfile(ingredient.getName(), grams,
                    coefficients.getOrDefault(ingredient.getId(), Map.of())));
        }
        Integer conversionVersion = maxConversion;
        if (conversionVersion == null) {
            conversionVersion = unitConversionRepository.findMaxConversionVersion();
        }
        if (conversionVersion == null) {
            conversionVersion = 0;
        }
        Integer coefficientSetVersion = activeSet != null ? activeSet.getVersionNo() : 0;
        return new ProfileBundle(profiles, coefficientSetVersion, conversionVersion);
    }

    private IngredientProfile profileOf(ProfileBundle bundle, IngredientMaster ingredient) {
        return ingredient != null ? bundle.profiles().get(ingredient.getId()) : null;
    }

    private static String nameOf(IngredientMaster ingredient) {
        return ingredient != null ? ingredient.getName() : "";
    }

    // ---------- 재료 저장 · standard_g ----------

    private List<Long> saveLogIngredients(CookingLog log, List<LogIngredientInput> inputs) {
        List<Long> unconvertible = new ArrayList<>();
        if (inputs == null) {
            return unconvertible;
        }
        int idx = 0;
        for (LogIngredientInput in : inputs) {
            IngredientMaster ingredient = ingredientMasterRepository.findById(in.ingredientId()).orElse(null);
            BigDecimal standardG = computeStandardG(ingredient, in.quantity(), in.unit());
            CookingLogIngredient row = new CookingLogIngredient(log, ingredient, in.quantity(), in.unit(),
                    standardG, in.sortOrder() != null ? in.sortOrder() : idx);
            row = logIngredientRepository.saveAndFlush(row);
            if (standardG == null) {
                unconvertible.add(row.getId());
            }
            idx++;
        }
        return unconvertible;
    }

    /**
     * standard_g 계산. RecipeTxService와 동일 규칙이다 (G 그대로, KG x1000,
     * 그 외는 unit_conversion 최신 행, ML/L은 density 폴백, 불가면 null).
     * 환산 불가여도 기록 생성을 막지 않고 제외 재료로 분석에 반영한다 (상세 설계 2단계 9쪽).
     */
    private BigDecimal computeStandardG(IngredientMaster ingredient, BigDecimal quantity, String unit) {
        if (ingredient == null || quantity == null || unit == null) {
            return null;
        }
        switch (unit) {
            case "G":
                return quantity;
            case "KG":
                return quantity.multiply(new BigDecimal("1000"));
            default:
                List<UnitConversion> rows = unitConversionRepository
                        .findLatestByIngredientAndUnit(ingredient.getId(), unit, PageRequest.of(0, 1));
                if (!rows.isEmpty()) {
                    return quantity.multiply(rows.get(0).getGramsPerUnit());
                }
                if (("ML".equals(unit) || "L".equals(unit)) && ingredient.getDensityGPerMl() != null) {
                    BigDecimal ml = "L".equals(unit) ? quantity.multiply(new BigDecimal("1000")) : quantity;
                    return ml.multiply(ingredient.getDensityGPerMl());
                }
                return null;
        }
    }

    // ---------- 응답 구성 ----------

    private LogResponse buildResponse(CookingLog log, AnalysisResult freshResult) {
        List<LogIngredientDetail> ingredients = logIngredientRepository
                .findByCookingLog_IdOrderBySortOrderAscIdAsc(log.getId()).stream()
                .map(r -> new LogIngredientDetail(r.getId(),
                        r.getIngredient() != null ? r.getIngredient().getId() : null,
                        r.getIngredient() != null ? r.getIngredient().getName() : null,
                        r.getQuantity(), r.getUnit(), r.getStandardG(), r.getSortOrder()))
                .toList();
        Integer versionNo = null;
        RecipeVersion version = log.getRecipeVersion();
        if (version != null) {
            versionNo = version.getVersionNo();
        }
        SnapshotSummary summary = buildSnapshotSummary(log, freshResult);
        return new LogResponse(log.getId(), log.getRecipeId(), log.getRecipeVersionId(), versionNo,
                log.getCookedAt(), log.getMainWeightGActual(), log.getMemo(), log.getLatestSnapshotId(),
                log.getLockVersion(), ingredients, summary, log.getCreatedAt(), log.getUpdatedAt());
    }

    /**
     * 최신 스냅샷 요약. 점수·버전·제외 재료는 저장된 스냅샷 행이 정본이다.
     * tasteRatios는 정규화 점수에서 도출할 수 있을 때 채우고, changedIngredients는 저장된
     * 기준/실제 재료 수량 대조로 재구성한다. 방금 분석한 경우(freshResult)에는 차단 시에도
     * 정확한 비율을 결과에서 직접 채운다 (과제 요구: 차단 응답에 비율 포함).
     */
    private SnapshotSummary buildSnapshotSummary(CookingLog log, AnalysisResult freshResult) {
        Long snapshotId = log.getLatestSnapshotId();
        if (snapshotId == null) {
            return null;
        }
        AnalysisSnapshot snapshot = snapshotRepository.findById(snapshotId).orElse(null);
        if (snapshot == null) {
            return null;
        }
        List<TasteDetail> tastes = snapshotTasteRepository.findBySnapshot_IdOrderByIdAsc(snapshotId).stream()
                .map(t -> new TasteDetail(t.getTaste(), t.getBaseScore(), t.getActualScore()))
                .toList();

        List<TasteRatioDetail> ratios = new ArrayList<>();
        if (freshResult != null && freshResult.sweetSaltyRatioBase() != null
                || freshResult != null && freshResult.sweetSaltyRatioActual() != null) {
            ratios.add(new TasteRatioDetail("SWEET:SALTY",
                    freshResult.sweetSaltyRatioBase(), freshResult.sweetSaltyRatioActual()));
        } else {
            // 저장된 정규화 점수에서도 비율은 복원된다 (같은 분모로 나눈 값이라 원합산 비율과 같다).
            TasteDetail sweet = tastes.stream().filter(t -> "SWEET".equals(t.taste())).findFirst().orElse(null);
            TasteDetail salty = tastes.stream().filter(t -> "SALTY".equals(t.taste())).findFirst().orElse(null);
            if (sweet != null && salty != null) {
                BigDecimal baseRatio = ratioOf(sweet.baseScore(), salty.baseScore());
                BigDecimal actualRatio = ratioOf(sweet.actualScore(), salty.actualScore());
                if (baseRatio != null || actualRatio != null) {
                    ratios.add(new TasteRatioDetail("SWEET:SALTY", baseRatio, actualRatio));
                }
            }
        }

        return new SnapshotSummary(snapshot.getId(), snapshot.getNormalized(), snapshot.getBlockReason(),
                tastes, ratios, buildChangedIngredients(log),
                snapshot.getCoefficientSetVersion(), snapshot.getConversionVersion(),
                snapshot.getFormulaVersion(), parseExcluded(snapshot.getExcludedIngredients()),
                snapshot.getCreatedAt());
    }

    private BigDecimal ratioOf(BigDecimal sweet, BigDecimal salty) {
        if (sweet == null || salty == null || salty.signum() == 0) {
            return null;
        }
        return sweet.divide(salty, 10, java.math.RoundingMode.HALF_UP);
    }

    /**
     * 기준 버전 재료 vs 실제 재료를 이름 기준으로 대조해 달라진 조미료를 만든다 (표기: "2 TBSP").
     * 대상은 조미료(is_seasoning)만이다: 주재료는 mainWeightGActual로 따로 표현되므로
     * 실제 재료 목록에 없다고 '변경된 조미료'로 표시하지 않는다 (상세 설계 2단계 11쪽).
     */
    private List<ChangedIngredientDetail> buildChangedIngredients(CookingLog log) {
        List<RecipeIngredient> baseRows = recipeIngredientRepository
                .findByRecipeVersion_IdOrderBySortOrderAscIdAsc(log.getRecipeVersionId());
        List<CookingLogIngredient> actualRows =
                logIngredientRepository.findByCookingLog_IdOrderBySortOrderAscIdAsc(log.getId());
        Map<String, String> baseQty = new LinkedHashMap<>();
        baseRows.stream()
                .filter(r -> r.getIngredient() != null && Boolean.TRUE.equals(r.getIngredient().getSeasoning()))
                .forEach(r -> baseQty.put(nameOf(r.getIngredient()), qtyText(r.getQuantity(), r.getUnit())));
        Map<String, String> actualQty = new LinkedHashMap<>();
        actualRows.stream()
                .filter(r -> r.getIngredient() != null && Boolean.TRUE.equals(r.getIngredient().getSeasoning()))
                .forEach(r -> actualQty.put(nameOf(r.getIngredient()), qtyText(r.getQuantity(), r.getUnit())));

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

    // ---------- 검증 · 공통 ----------

    private void validateLogBody(LocalDateTime cookedAt, BigDecimal mainWeightGActual,
                                 List<LogIngredientInput> ingredients, String memo,
                                 Map<String, Object> errors) {
        if (mainWeightGActual != null && mainWeightGActual.signum() < 0) {
            errors.put("mainWeightGActual", "mainWeightGActual must be >= 0");
        }
        if (memo != null && memo.length() > 1000) {
            errors.put("memo", "memo must be at most 1000 characters");
        }
        validateIngredients(ingredients, errors);
    }

    private void validateIngredients(List<LogIngredientInput> ingredients, Map<String, Object> errors) {
        if (ingredients == null) {
            return;
        }
        for (int i = 0; i < ingredients.size(); i++) {
            LogIngredientInput in = ingredients.get(i);
            String prefix = "ingredients[" + i + "]";
            if (in == null) {
                errors.put(prefix, "ingredient entry is required");
                continue;
            }
            if (in.ingredientId() == null) {
                errors.put(prefix + ".ingredientId", "ingredientId is required");
            } else if (!ingredientMasterRepository.existsById(in.ingredientId())) {
                errors.put(prefix + ".ingredientId", "ingredient not found: " + in.ingredientId());
            }
            if (in.quantity() == null) {
                errors.put(prefix + ".quantity", "quantity is required");
            } else if (in.quantity().signum() < 0) {
                errors.put(prefix + ".quantity", "quantity must be >= 0");
            }
            if (in.unit() == null || !CookingLogIngredient.UNITS.contains(in.unit())) {
                errors.put(prefix + ".unit", "unit must be one of TBSP, TSP, G, KG, ML, L, PIECE, CUP, PINCH");
            }
        }
    }

    private RecipeVersion resolveVersion(Recipe recipe, Long recipeVersionId) {
        RecipeVersion version;
        if (recipeVersionId != null) {
            version = versionRepository.findById(recipeVersionId)
                    .orElseThrow(() -> new ValidationFailedException("recipeVersionId",
                            "recipe version not found: " + recipeVersionId));
            if (!recipe.getId().equals(version.getRecipeId()) || version.getVersionNo() < 1) {
                throw new ValidationFailedException("recipeVersionId",
                        "recipeVersionId does not belong to this recipe or is not confirmed");
            }
        } else {
            if (recipe.getCurrentVersionId() == null) {
                throw new RecipeNotReadyException(recipe.getStatus());
            }
            version = versionRepository.findById(recipe.getCurrentVersionId())
                    .orElseThrow(() -> new NotFoundException("현재 버전을 찾을 수 없습니다."));
        }
        return version;
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "인증된 사용자를 찾을 수 없습니다."));
    }

    private Recipe requireOwnedRecipe(Long recipeId, Long userId) {
        Recipe recipe = recipeRepository.findByIdAndDeletedAtIsNull(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        if (!userId.equals(recipe.getOwnerId())) {
            throw NotFoundException.recipe(recipeId);
        }
        return recipe;
    }

    /** 소유자 검증 + 존재 은닉: 타인 소유·삭제됨·없음은 전부 404. */
    private CookingLog requireOwnedLog(Long logId, Long userId) {
        CookingLog log = logRepository.findByIdAndDeletedAtIsNull(logId)
                .orElseThrow(() -> new NotFoundException("조리 기록을 찾을 수 없습니다. id=" + logId));
        if (!userId.equals(log.getOwnerId())) {
            throw new NotFoundException("조리 기록을 찾을 수 없습니다. id=" + logId);
        }
        return log;
    }
}
