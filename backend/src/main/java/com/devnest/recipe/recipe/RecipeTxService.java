package com.devnest.recipe.recipe;

import com.devnest.recipe.auth.User;
import com.devnest.recipe.auth.UserRepository;
import com.devnest.recipe.common.ApiException;
import com.devnest.recipe.common.InvalidStateException;
import com.devnest.recipe.common.MainWeightRequiredException;
import com.devnest.recipe.common.NotFoundException;
import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.common.VersionConflictException;
import com.devnest.recipe.ingredient.IngredientMaster;
import com.devnest.recipe.ingredient.IngredientMasterRepository;
import com.devnest.recipe.ingredient.UnitConversionRepository;
import com.devnest.recipe.recipe.RecipeDtos.IngredientDetail;
import com.devnest.recipe.recipe.RecipeDtos.IngredientInput;
import com.devnest.recipe.recipe.RecipeDtos.PageResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeCreateRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeDetailResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeDraftUpsertRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipePatchRequest;
import com.devnest.recipe.recipe.RecipeDtos.RecipeResponse;
import com.devnest.recipe.recipe.RecipeDtos.RecipeVersionCreateRequest;
import com.devnest.recipe.recipe.RecipeDtos.StepDetail;
import com.devnest.recipe.recipe.RecipeDtos.StepInput;
import com.devnest.recipe.recipe.RecipeDtos.VersionDetail;
import com.devnest.recipe.recipe.RecipeDtos.VersionSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Recipe 도메인의 트랜잭션 경계 빈 (결정 5).
 * 버전 채번·current 포인터 교체는 이 빈의 단일 트랜잭션 안에서만 수행하고,
 * 경합 예외를 잡아 재시도하는 오케스트레이터(RecipeService)는 트랜잭션 밖에 둔다
 * (자기 호출로 @Transactional이 무력화되지 않게 빈을 분리했다).
 */
@Service
public class RecipeTxService {

    private final RecipeRepository recipeRepository;
    private final RecipeVersionRepository versionRepository;
    private final RecipeIngredientRepository ingredientRepository;
    private final RecipeStepRepository stepRepository;
    private final TagRepository tagRepository;
    private final RecipeTagRepository recipeTagRepository;
    private final IngredientMasterRepository ingredientMasterRepository;
    private final UnitConversionRepository unitConversionRepository;
    private final UserRepository userRepository;

    public RecipeTxService(RecipeRepository recipeRepository,
                           RecipeVersionRepository versionRepository,
                           RecipeIngredientRepository ingredientRepository,
                           RecipeStepRepository stepRepository,
                           TagRepository tagRepository,
                           RecipeTagRepository recipeTagRepository,
                           IngredientMasterRepository ingredientMasterRepository,
                           UnitConversionRepository unitConversionRepository,
                           UserRepository userRepository) {
        this.recipeRepository = recipeRepository;
        this.versionRepository = versionRepository;
        this.ingredientRepository = ingredientRepository;
        this.stepRepository = stepRepository;
        this.tagRepository = tagRepository;
        this.recipeTagRepository = recipeTagRepository;
        this.ingredientMasterRepository = ingredientMasterRepository;
        this.unitConversionRepository = unitConversionRepository;
        this.userRepository = userRepository;
    }

    // ---------- 생성 ----------

    @Transactional
    public RecipeDetailResponse create(Long userId, RecipeCreateRequest req) {
        User owner = requireUser(userId);
        Map<String, Object> errors = new LinkedHashMap<>();
        String sourceType = req.sourceType() != null ? req.sourceType() : "DIRECT";
        if (!Recipe.SOURCE_TYPES.contains(sourceType)) {
            errors.put("sourceType", "must be one of DIRECT, SNS_URL");
        }
        String visibility = req.visibility() != null ? req.visibility() : "PRIVATE";
        if (!Recipe.VISIBILITIES.contains(visibility)) {
            errors.put("visibility", "must be one of PRIVATE, PUBLIC");
        }
        validateVersionContent(req.category(), req.mainIngredientId(), req.mainWeightG(), req.servingCount(),
                req.ingredients(), req.steps(), errors);
        // B안 (2026-10-23 확정): 초안(version_no=0)은 주재료 중량 없이 저장 허용.
        // 중량 강제는 확정(confirm) 시점에만 한다 (assertConfirmable 참조).
        // DDL ck_version_ready_main도 version_no>=1(확정본)에만 조건부로 강제한다.
        validateTagNames(req.tags(), errors);
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }

        Recipe recipe = new Recipe(owner, req.title(), sourceType, req.sourceUrl(), visibility, "DRAFT");
        recipe = recipeRepository.saveAndFlush(recipe);

        IngredientMaster mainIngredient = req.mainIngredientId() != null
                ? ingredientMasterRepository.findById(req.mainIngredientId()).orElse(null) : null;
        RecipeVersion draft = RecipeVersion.builder()
                .recipe(recipe)
                .versionNo(0)
                .category(req.category())
                .denominatorType("MAIN_100G")
                .mainIngredient(mainIngredient)
                .mainWeightG(req.mainWeightG())
                .servingCount(req.servingCount())
                .confirmedAt(LocalDateTime.now())
                .build();
        draft = versionRepository.saveAndFlush(draft);

        List<Long> unconvertible = saveContents(draft, req.ingredients(), req.steps());
        replaceTags(recipe, req.tags());
        recipeRepository.flush();
        return buildDetail(recipe, unconvertible);
    }

    // ---------- 조회 ----------

    @Transactional(readOnly = true)
    public PageResponse<RecipeResponse> list(Long userId, String q, String status, String tag, Pageable pageable) {
        requireUser(userId);
        Page<Recipe> page = recipeRepository.search(userId,
                (q == null || q.isBlank()) ? null : q, status,
                (tag == null || tag.isBlank()) ? null : tag, pageable);
        List<RecipeResponse> content = page.getContent().stream().map(this::buildBase).toList();
        return new PageResponse<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public RecipeDetailResponse getDetail(Long userId, Long recipeId) {
        requireUser(userId);
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        return buildDetail(recipe, null);
    }

    @Transactional(readOnly = true)
    public List<VersionSummary> listVersions(Long userId, Long recipeId) {
        requireUser(userId);
        requireOwnedRecipe(recipeId, userId);
        return versionRepository
                .findByRecipe_IdAndVersionNoGreaterThanEqualOrderByVersionNoDesc(recipeId, 1)
                .stream()
                .map(v -> new VersionSummary(v.getVersionNo(), v.getConfirmedAt(), v.getCategory(), v.getMainWeightG()))
                .toList();
    }

    @Transactional(readOnly = true)
    public VersionDetail getVersion(Long userId, Long recipeId, Integer versionNo) {
        requireUser(userId);
        requireOwnedRecipe(recipeId, userId);
        RecipeVersion version = versionRepository.findByRecipe_IdAndVersionNo(recipeId, versionNo)
                .orElseThrow(() -> new NotFoundException("버전을 찾을 수 없습니다. versionNo=" + versionNo));
        return buildVersionDetail(version);
    }

    // ---------- 수정·삭제 ----------

    @Transactional
    public RecipeResponse patch(Long userId, Long recipeId, RecipePatchRequest req) {
        requireUser(userId);
        if (req.lockVersion() == null) {
            throw new ValidationFailedException("lockVersion", "lockVersion is required");
        }
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        if (!req.lockVersion().equals(recipe.getLockVersion())) {
            throw new VersionConflictException("다른 곳에서 먼저 수정됐습니다. lockVersion이 일치하지 않습니다.");
        }
        Map<String, Object> errors = new LinkedHashMap<>();
        if (req.title() != null && req.title().isBlank()) {
            errors.put("title", "title must not be blank");
        }
        if (req.visibility() != null && !Recipe.VISIBILITIES.contains(req.visibility())) {
            errors.put("visibility", "must be one of PRIVATE, PUBLIC");
        }
        validateTagNames(req.tags(), errors);
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }
        if (req.title() != null) {
            recipe.setTitle(req.title());
        }
        if (req.visibility() != null) {
            recipe.setVisibility(req.visibility());
        }
        if (req.tags() != null) {
            replaceTags(recipe, req.tags());
        }
        // 낙관적 락 검사가 커밋이 아닌 이 지점에서 일어나도록 강제 flush 한다.
        recipeRepository.flush();
        return buildBase(recipe);
    }

    @Transactional
    public void delete(Long userId, Long recipeId) {
        requireUser(userId);
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        recipe.setDeletedAt(LocalDateTime.now());
        recipeRepository.save(recipe);
    }

    // ---------- 확정 (confirm) ----------

    /** 재시도에 들어가기 전 사전 검사(읽기 전용). */
    @Transactional(readOnly = true)
    public void checkConfirmable(Long userId, Long recipeId) {
        requireUser(userId);
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        assertConfirmable(recipe);
    }

    @Transactional
    public RecipeDetailResponse confirm(Long userId, Long recipeId) {
        Recipe recipe = recipeRepository.findByIdForUpdate(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        assertOwnedAndAlive(recipe, userId);
        RecipeVersion draft = assertConfirmable(recipe);

        int updated = versionRepository.confirmDraft(draft.getId(), 1, LocalDateTime.now());
        if (updated != 1) {
            throw new ObjectOptimisticLockingFailureException(RecipeVersion.class.getName(), draft.getId());
        }
        // confirmDraft의 clearAutomatically로 영속성 컨텍스트가 비워졌으므로 락 조회로 다시 읽는다.
        Recipe reloaded = recipeRepository.findByIdForUpdate(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        RecipeVersion v1 = versionRepository.findById(draft.getId())
                .orElseThrow(() -> new NotFoundException("확정된 버전을 찾을 수 없습니다."));
        reloaded.setCurrentVersion(v1);
        reloaded.setCurrentVersionNo(1);
        reloaded.setStatus("READY");
        recipeRepository.save(reloaded);
        recipeRepository.flush();
        return buildDetail(reloaded, null);
    }

    private RecipeVersion assertConfirmable(Recipe recipe) {
        if (!"DRAFT".equals(recipe.getStatus())) {
            throw new InvalidStateException("DRAFT 상태의 레시피만 확정할 수 있습니다.", recipe.getStatus());
        }
        RecipeVersion draft = versionRepository.findByRecipe_IdAndVersionNo(recipe.getId(), 0)
                .orElseThrow(() -> new InvalidStateException("확정할 초안(version_no=0)이 없습니다.", recipe.getStatus()));
        if ("STIR_FRY_GRILL".equals(draft.getCategory()) && draft.getMainWeightG() == null) {
            throw new MainWeightRequiredException("STIR_FRY_GRILL 레시피는 확정 전에 주재료 중량(mainWeightG)이 필요합니다.");
        }
        return draft;
    }

    // ---------- 버전 개정 ----------

    /** 사전 검사(읽기 전용): 상태·lockVersion 불일치는 재시도 없이 즉시 실패시킨다. */
    @Transactional(readOnly = true)
    public void checkVersionCreatable(Long userId, Long recipeId, Integer lockVersion) {
        requireUser(userId);
        if (lockVersion == null) {
            throw new ValidationFailedException("lockVersion", "lockVersion is required");
        }
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        assertVersionCreatable(recipe, lockVersion);
    }

    @Transactional
    public RecipeDetailResponse createVersion(Long userId, Long recipeId, RecipeVersionCreateRequest req) {
        Recipe recipe = recipeRepository.findByIdForUpdate(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        assertOwnedAndAlive(recipe, userId);
        if (req.lockVersion() == null) {
            throw new ValidationFailedException("lockVersion", "lockVersion is required");
        }
        assertVersionCreatable(recipe, req.lockVersion());

        Map<String, Object> errors = new LinkedHashMap<>();
        validateVersionContent(req.category(), req.mainIngredientId(), req.mainWeightG(), req.servingCount(),
                req.ingredients(), req.steps(), errors);
        if ("STIR_FRY_GRILL".equals(req.category()) && req.mainWeightG() == null) {
            errors.put("mainWeightG", "mainWeightG is required for STIR_FRY_GRILL");
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }

        int newVersionNo = recipe.getCurrentVersionNo() + 1;
        IngredientMaster mainIngredient = req.mainIngredientId() != null
                ? ingredientMasterRepository.findById(req.mainIngredientId()).orElse(null) : null;
        RecipeVersion version = RecipeVersion.builder()
                .recipe(recipe)
                .versionNo(newVersionNo)
                .category(req.category())
                .denominatorType("MAIN_100G")
                .mainIngredient(mainIngredient)
                .mainWeightG(req.mainWeightG())
                .servingCount(req.servingCount())
                .confirmedAt(LocalDateTime.now())
                .build();
        version = versionRepository.saveAndFlush(version);

        List<Long> unconvertible = saveContents(version, req.ingredients(), req.steps());
        recipe.setCurrentVersion(version);
        recipe.setCurrentVersionNo(newVersionNo);
        recipeRepository.save(recipe);
        recipeRepository.flush();
        return buildDetail(recipe, unconvertible);
    }

    private void assertVersionCreatable(Recipe recipe, Integer lockVersion) {
        if (!"READY".equals(recipe.getStatus())) {
            throw new InvalidStateException("READY 상태의 레시피만 개정할 수 있습니다.", recipe.getStatus());
        }
        if (!lockVersion.equals(recipe.getLockVersion())) {
            throw new VersionConflictException("다른 곳에서 먼저 수정됐습니다. lockVersion이 일치하지 않습니다.");
        }
    }

    // ---------- 초안 저장 (draft upsert, SC-09 연결) ----------

    /** 사전 검사(읽기 전용): 상태·lockVersion 불일치는 재시도 없이 즉시 실패시킨다 (createVersion과 동일 정책). */
    @Transactional(readOnly = true)
    public void checkDraftUpdatable(Long userId, Long recipeId, Integer lockVersion) {
        requireUser(userId);
        if (lockVersion == null) {
            throw new ValidationFailedException("lockVersion", "lockVersion is required");
        }
        Recipe recipe = requireOwnedRecipe(recipeId, userId);
        assertDraftUpdatable(recipe, lockVersion);
    }

    /**
     * PUT /recipes/{id}/draft: DRAFT 레시피의 초안 버전(version_no=0)을 upsert한다.
     * URL 수집 레시피는 start-structuring 후에도 초안 행이 없어 이 경로가 생성까지 담당한다.
     * 레시피 행 자체는 건드리지 않으므로 Recipe.lockVersion은 변하지 않는다
     * (초안 내용은 recipe_version 행에만 있고, 충돌 검사는 요청 lockVersion과 현재값의 대조로 한다).
     */
    @Transactional
    public RecipeDetailResponse saveDraft(Long userId, Long recipeId, RecipeDraftUpsertRequest req) {
        Recipe recipe = recipeRepository.findByIdForUpdate(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        assertOwnedAndAlive(recipe, userId);
        if (req.lockVersion() == null) {
            throw new ValidationFailedException("lockVersion", "lockVersion is required");
        }
        assertDraftUpdatable(recipe, req.lockVersion());

        Map<String, Object> errors = new LinkedHashMap<>();
        validateVersionContent(req.category(), req.mainIngredientId(), req.mainWeightG(), req.servingCount(),
                req.ingredients(), req.steps(), errors);
        // B안 (2026-10-23 확정): 초안 저장은 확정용 중량 강제(MAIN_WEIGHT_REQUIRED)를 적용하지 않는다.
        // STIR_FRY_GRILL이어도 중량 없이 저장하고, 차단은 confirm 시점(assertConfirmable)에만 한다.
        if (!errors.isEmpty()) {
            throw new ValidationFailedException(errors);
        }

        IngredientMaster mainIngredient = req.mainIngredientId() != null
                ? ingredientMasterRepository.findById(req.mainIngredientId()).orElse(null) : null;
        RecipeVersion draft = versionRepository.findByRecipe_IdAndVersionNo(recipeId, 0).orElse(null);
        if (draft == null) {
            // 생성 경로: create와 동일하게 denominatorType="MAIN_100G"로 초안을 만든다.
            draft = RecipeVersion.builder()
                    .recipe(recipe)
                    .versionNo(0)
                    .category(req.category())
                    .denominatorType("MAIN_100G")
                    .mainIngredient(mainIngredient)
                    .mainWeightG(req.mainWeightG())
                    .servingCount(req.servingCount())
                    .confirmedAt(LocalDateTime.now())
                    .build();
            draft = versionRepository.saveAndFlush(draft);
            List<Long> unconvertible = saveContents(draft, req.ingredients(), req.steps());
            recipeRepository.flush();
            return buildDetail(recipe, unconvertible);
        }

        // 교체 경로: RecipeVersion 불변 설계를 유지하기 위해 내용 필드는 벌크 업데이트로 바꾼다 (confirmDraft와 동일 방식).
        int updated = versionRepository.updateDraftContent(draft.getId(), req.category(), mainIngredient,
                req.mainWeightG(), req.servingCount());
        if (updated != 1) {
            throw new ObjectOptimisticLockingFailureException(RecipeVersion.class.getName(), draft.getId());
        }
        // updateDraftContent의 clearAutomatically로 영속성 컨텍스트가 비워졌으므로 락 조회로 다시 읽는다 (confirm과 동일).
        Recipe reloaded = recipeRepository.findByIdForUpdate(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        RecipeVersion reloadedDraft = versionRepository.findById(draft.getId())
                .orElseThrow(() -> new NotFoundException("초안 버전을 찾을 수 없습니다."));
        ingredientRepository.deleteAllByRecipeVersionId(reloadedDraft.getId());
        stepRepository.deleteAllByRecipeVersionId(reloadedDraft.getId());
        List<Long> unconvertible = saveContents(reloadedDraft, req.ingredients(), req.steps());
        recipeRepository.flush();
        return buildDetail(reloaded, unconvertible);
    }

    private void assertDraftUpdatable(Recipe recipe, Integer lockVersion) {
        if (!"DRAFT".equals(recipe.getStatus())) {
            throw new InvalidStateException("DRAFT 상태의 레시피만 초안을 저장할 수 있습니다.", recipe.getStatus());
        }
        if (!lockVersion.equals(recipe.getLockVersion())) {
            throw new VersionConflictException("다른 곳에서 먼저 수정됐습니다. lockVersion이 일치하지 않습니다.");
        }
    }

    // ---------- 공통 헬퍼 ----------

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "인증된 사용자를 찾을 수 없습니다."));
    }

    /** 소유자 검증 + 존재 은닉: 타인 소유·삭제됨·없음은 전부 404. */
    private Recipe requireOwnedRecipe(Long recipeId, Long userId) {
        Recipe recipe = recipeRepository.findByIdAndDeletedAtIsNull(recipeId)
                .orElseThrow(() -> NotFoundException.recipe(recipeId));
        if (!userId.equals(recipe.getOwnerId())) {
            throw NotFoundException.recipe(recipeId);
        }
        return recipe;
    }

    private void assertOwnedAndAlive(Recipe recipe, Long userId) {
        if (recipe.getDeletedAt() != null || !userId.equals(recipe.getOwnerId())) {
            throw NotFoundException.recipe(recipe.getId());
        }
    }

    private void validateTagNames(List<String> tags, Map<String, Object> errors) {
        if (tags == null) {
            return;
        }
        for (String name : tags) {
            if (name == null || name.isBlank()) {
                errors.put("tags", "tag name must not be blank");
                return;
            }
            if (name.trim().length() > 50) {
                errors.put("tags", "tag name must be at most 50 characters");
                return;
            }
        }
    }

    private void validateVersionContent(String category, Long mainIngredientId, BigDecimal mainWeightG,
                                        BigDecimal servingCount, List<IngredientInput> ingredients,
                                        List<StepInput> steps, Map<String, Object> errors) {
        if (category == null || category.isBlank()) {
            errors.put("category", "category is required");
        } else if (!RecipeVersion.CATEGORIES.contains(category)) {
            errors.put("category", "must be one of STIR_FRY_GRILL, SOUP_STEW, RICE_NOODLE, OTHER");
        }
        if (mainIngredientId != null && !ingredientMasterRepository.existsById(mainIngredientId)) {
            errors.put("mainIngredientId", "ingredient not found: " + mainIngredientId);
        }
        if (mainWeightG != null && mainWeightG.signum() < 0) {
            errors.put("mainWeightG", "mainWeightG must be >= 0");
        }
        if (servingCount != null && servingCount.signum() < 0) {
            errors.put("servingCount", "servingCount must be >= 0");
        }
        if (ingredients != null) {
            for (int i = 0; i < ingredients.size(); i++) {
                IngredientInput in = ingredients.get(i);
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
                if (in.unit() == null || !RecipeIngredient.UNITS.contains(in.unit())) {
                    errors.put(prefix + ".unit", "unit must be one of TBSP, TSP, G, KG, ML, L, PIECE, CUP, PINCH");
                }
                if (in.originalText() != null && in.originalText().length() > 100) {
                    errors.put(prefix + ".originalText", "originalText must be at most 100 characters");
                }
            }
        }
        if (steps != null) {
            List<Integer> seen = new ArrayList<>();
            for (int i = 0; i < steps.size(); i++) {
                StepInput in = steps.get(i);
                String prefix = "steps[" + i + "]";
                if (in == null) {
                    errors.put(prefix, "step entry is required");
                    continue;
                }
                if (in.stepNo() == null || in.stepNo() < 1) {
                    errors.put(prefix + ".stepNo", "stepNo must be >= 1");
                } else if (seen.contains(in.stepNo())) {
                    errors.put(prefix + ".stepNo", "duplicate stepNo: " + in.stepNo());
                } else {
                    seen.add(in.stepNo());
                }
                if (in.content() == null || in.content().isBlank()) {
                    errors.put(prefix + ".content", "content is required");
                }
            }
        }
    }

    /** 재료·순서를 저장하고 standard_g를 서버가 계산한다. 환산 불가 행의 id 목록을 반환한다. */
    private List<Long> saveContents(RecipeVersion version, List<IngredientInput> ingredients,
                                    List<StepInput> steps) {
        List<Long> unconvertible = new ArrayList<>();
        if (ingredients != null) {
            int idx = 0;
            for (IngredientInput in : ingredients) {
                IngredientMaster ingredient = ingredientMasterRepository.findById(in.ingredientId()).orElse(null);
                BigDecimal standardG = computeStandardG(ingredient, in.quantity(), in.unit());
                RecipeIngredient row = new RecipeIngredient(version, ingredient, in.quantity(), in.unit(),
                        in.originalText(), in.isMain() != null ? in.isMain() : false,
                        in.sortOrder() != null ? in.sortOrder() : idx, standardG);
                row = ingredientRepository.saveAndFlush(row);
                if (standardG == null) {
                    unconvertible.add(row.getId());
                }
                idx++;
            }
        }
        if (steps != null) {
            for (StepInput in : steps) {
                stepRepository.saveAndFlush(new RecipeStep(version, in.stepNo(), in.content()));
            }
        }
        return unconvertible;
    }

    /**
     * standard_g 계산: G는 그대로, KG는 x1000, 그 외 단위는 unit_conversion의
     * (ingredient_id, from_unit) 최대 conversion_version 행으로 계산하고,
     * ML/L은 환산 행이 없으면 ingredient_master.density_g_per_ml로 계산한다. 불가면 null.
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
                List<com.devnest.recipe.ingredient.UnitConversion> rows = unitConversionRepository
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

    private void replaceTags(Recipe recipe, List<String> tagNames) {
        recipeTagRepository.deleteByRecipe_Id(recipe.getId());
        recipeTagRepository.flush();
        if (tagNames == null) {
            return;
        }
        List<String> distinct = tagNames.stream().map(String::trim).distinct().toList();
        for (String name : distinct) {
            Tag tag = tagRepository.findByName(name)
                    .orElseGet(() -> tagRepository.saveAndFlush(new Tag(name)));
            recipeTagRepository.save(new RecipeTag(recipe, tag));
        }
        recipeTagRepository.flush();
    }

    private RecipeResponse buildBase(Recipe recipe) {
        List<String> tags = recipeTagRepository.findByRecipe_Id(recipe.getId()).stream()
                .map(rt -> rt.getTag().getName())
                .sorted()
                .toList();
        return new RecipeResponse(recipe.getId(), recipe.getTitle(), recipe.getSourceType(), recipe.getSourceUrl(),
                recipe.getStatus(), recipe.getVisibility(), recipe.getCurrentVersionId(),
                recipe.getCurrentVersionNo(), recipe.getLockVersion(), tags,
                "URL_ONLY".equals(recipe.getStatus()), recipe.getCreatedAt(), recipe.getUpdatedAt());
    }

    private RecipeDetailResponse buildDetail(Recipe recipe, List<Long> unconvertibleIngredientIds) {
        VersionDetail current = null;
        if (recipe.getCurrentVersionId() != null) {
            current = versionRepository.findById(recipe.getCurrentVersionId())
                    .map(this::buildVersionDetail).orElse(null);
        }
        VersionDetail draft = null;
        if ("DRAFT".equals(recipe.getStatus())) {
            draft = versionRepository.findByRecipe_IdAndVersionNo(recipe.getId(), 0)
                    .map(this::buildVersionDetail).orElse(null);
        }
        return RecipeDetailResponse.of(buildBase(recipe), current, draft, unconvertibleIngredientIds);
    }

    private VersionDetail buildVersionDetail(RecipeVersion version) {
        List<IngredientDetail> ingredients = ingredientRepository
                .findByRecipeVersion_IdOrderBySortOrderAscIdAsc(version.getId()).stream()
                .map(ri -> new IngredientDetail(ri.getId(),
                        ri.getIngredient() != null ? ri.getIngredient().getId() : null,
                        ri.getIngredient() != null ? ri.getIngredient().getName() : null,
                        ri.getQuantity(), ri.getUnit(), ri.getOriginalText(), ri.getMain(),
                        ri.getSortOrder(), ri.getStandardG()))
                .toList();
        List<StepDetail> steps = stepRepository.findByRecipeVersion_IdOrderByStepNoAsc(version.getId()).stream()
                .map(s -> new StepDetail(s.getId(), s.getStepNo(), s.getContent()))
                .toList();
        return new VersionDetail(version.getVersionNo(), version.getCategory(), version.getDenominatorType(),
                version.getMainIngredient() != null ? version.getMainIngredient().getId() : null,
                version.getMainWeightG(), version.getServingCount(), version.getConfirmedAt(),
                ingredients, steps);
    }
}
