package com.devnest.recipe.ingredient;

import com.devnest.recipe.common.NotFoundException;
import com.devnest.recipe.common.ValidationFailedException;
import com.devnest.recipe.ingredient.IngredientDtos.AutocompleteItem;
import com.devnest.recipe.ingredient.IngredientDtos.IngredientDetail;
import com.devnest.recipe.ingredient.IngredientDtos.SubstituteItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ingredient 도메인 (상세 설계 2단계 12쪽).
 * 재료 마스터는 전역 데이터라 소유자 검증이 없고, 없는 재료는 일반 규칙대로 404 NOT_FOUND다.
 * 조회 전용 도메인이라 오케스트레이터 없이 읽기 트랜잭션으로 바로 구현한다.
 */
@Service
@Transactional(readOnly = true)
public class IngredientService {

    /** 자동완성 반환 상한. 명세에 상한 규정이 없어 자체 기본값으로 둔다. */
    static final int AUTOCOMPLETE_LIMIT = 20;

    /** convertibleUnits의 표시 순서 (닫힌 단위 목록과 같은 순서). */
    private static final List<String> UNIT_ORDER =
            List.of("TBSP", "TSP", "G", "KG", "ML", "L", "PIECE", "CUP", "PINCH");

    private final IngredientMasterRepository masterRepository;
    private final IngredientAliasRepository aliasRepository;
    private final IngredientSubstituteRepository substituteRepository;
    private final UnitConversionRepository unitConversionRepository;

    public IngredientService(IngredientMasterRepository masterRepository,
                             IngredientAliasRepository aliasRepository,
                             IngredientSubstituteRepository substituteRepository,
                             UnitConversionRepository unitConversionRepository) {
        this.masterRepository = masterRepository;
        this.aliasRepository = aliasRepository;
        this.substituteRepository = substituteRepository;
        this.unitConversionRepository = unitConversionRepository;
    }

    /**
     * 자동완성: ingredient_master.name과 ingredient_alias.alias를 함께 검색해 표준 재료로 돌려준다.
     * 이름 매칭을 먼저, 별칭 매칭을 뒤에 두며 같은 재료는 이름 매칭(NAME) 우선으로 한 번만 반환한다.
     */
    public List<AutocompleteItem> autocomplete(String q) {
        if (q == null || q.isBlank()) {
            throw new ValidationFailedException("q", "q is required");
        }
        String keyword = q.trim();
        Map<Long, AutocompleteItem> byId = new LinkedHashMap<>();
        for (IngredientMaster master : masterRepository.findByNameContainingIgnoreCaseOrderByNameAsc(keyword)) {
            byId.put(master.getId(), toAutocomplete(master, "NAME", null));
        }
        for (IngredientAlias alias : aliasRepository.findByAliasContainingIgnoreCaseOrderByAliasAsc(keyword)) {
            IngredientMaster master = alias.getIngredient();
            byId.putIfAbsent(master.getId(), toAutocomplete(master, "ALIAS", alias.getAlias()));
        }
        List<AutocompleteItem> result = new ArrayList<>(byId.values());
        return result.size() > AUTOCOMPLETE_LIMIT ? result.subList(0, AUTOCOMPLETE_LIMIT) : result;
    }

    /** 재료 상세. convertibleUnits는 standard_g 환산이 가능한 단위만 내려준다. */
    public IngredientDetail getDetail(Long ingredientId) {
        IngredientMaster master = requireIngredient(ingredientId);
        return new IngredientDetail(master.getId(), master.getName(), master.getCategory(),
                master.getSeasoning(), master.getLiquid(), convertibleUnits(master));
    }

    /** 대체재 목록. 별칭과 섞어 반환하지 않는다 (상세 설계 2단계 12쪽). */
    public List<SubstituteItem> listSubstitutes(Long ingredientId) {
        IngredientMaster master = requireIngredient(ingredientId);
        return substituteRepository.findByIngredient_IdOrderByIdAsc(master.getId()).stream()
                .map(sub -> {
                    IngredientMaster target = sub.getSubstituteIngredient();
                    return new SubstituteItem(target.getId(), target.getName(), target.getCategory(),
                            target.getSeasoning(), target.getLiquid(), sub.getNote());
                })
                .toList();
    }

    private IngredientMaster requireIngredient(Long ingredientId) {
        return masterRepository.findById(ingredientId)
                .orElseThrow(() -> new NotFoundException("재료를 찾을 수 없습니다. id=" + ingredientId));
    }

    private AutocompleteItem toAutocomplete(IngredientMaster master, String matchedBy, String matchedAlias) {
        return new AutocompleteItem(master.getId(), master.getName(), master.getCategory(),
                master.getSeasoning(), master.getLiquid(), matchedBy, matchedAlias);
    }

    /**
     * 환산 가능 단위 산출은 standard_g 계산(RecipeTxService.computeStandardG)과 같은 규칙이다:
     * G·KG는 항상, 그 외 단위는 unit_conversion 행이 있을 때, ML·L은 환산 행이 없으면 밀도가 있을 때.
     */
    private List<String> convertibleUnits(IngredientMaster master) {
        List<String> available = new ArrayList<>();
        List<String> converted = unitConversionRepository.findDistinctUnitsByIngredient(master.getId());
        for (String unit : UNIT_ORDER) {
            boolean ok = switch (unit) {
                case "G", "KG" -> true;
                case "ML", "L" -> converted.contains(unit) || master.getDensityGPerMl() != null;
                default -> converted.contains(unit);
            };
            if (ok) {
                available.add(unit);
            }
        }
        return available;
    }
}
