package com.devnest.recipe.taste;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 맛 프로파일 분석의 순수 계산 전담 (상세 설계 1단계 서비스 책임 분리). DB에 쓰지 않는다.
 *
 * 확정 결정 반영:
 * - 결정 1(정밀도 B안): 1g 계수는 큰술 기준 원본 계수 / 큰술 환산 g으로 계산 시점에 도출한다.
 *   나눗셈 스케일 10, HALF_UP. 중간 반올림은 하지 않고 반올림은 표시 시점에만 한다.
 * - 결정 2(분모): MVP 분모는 MAIN_100G. 기준/실제 중 하나라도 주재료 중량이 없으면
 *   정규화 점수를 차단하되(block_reason 반환), 비율과 변경 조미료는 계산한다.
 */
@Service
public class TasteAnalysisService {

    private static final int DIV_SCALE = 10;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final UnitConversionService unitConversionService;

    public TasteAnalysisService(UnitConversionService unitConversionService) {
        this.unitConversionService = unitConversionService;
    }

    public TasteAnalysisService() {
        this(new UnitConversionService());
    }

    public AnalysisResult analyze(SideInput base, SideInput actual) {
        SideCalc baseCalc = calcSide(base);
        SideCalc actualCalc = calcSide(actual);

        List<String> excluded = new ArrayList<>();
        baseCalc.excluded().forEach(n -> { if (!excluded.contains(n)) excluded.add(n); });
        actualCalc.excluded().forEach(n -> { if (!excluded.contains(n)) excluded.add(n); });

        BlockReason block = blockReason(base, actual);
        boolean normalized = block == BlockReason.NONE;

        Map<Taste, TasteScore> scores = new EnumMap<>(Taste.class);
        for (Taste taste : Taste.values()) {
            BigDecimal baseRaw = baseCalc.raw().getOrDefault(taste, BigDecimal.ZERO);
            BigDecimal actualRaw = actualCalc.raw().getOrDefault(taste, BigDecimal.ZERO);
            BigDecimal baseNorm = normalized ? normalize(baseRaw, base.mainWeightG()) : null;
            BigDecimal actualNorm = normalized ? normalize(actualRaw, actual.mainWeightG()) : null;
            scores.put(taste, new TasteScore(baseRaw, actualRaw, baseNorm, actualNorm,
                    changeRate(baseRaw, actualRaw), notation(baseRaw, actualRaw)));
        }

        return new AnalysisResult(
                normalized,
                block,
                scores,
                ratio(scores.get(Taste.SWEET).baseRaw(), scores.get(Taste.SALTY).baseRaw()),
                ratio(scores.get(Taste.SWEET).actualRaw(), scores.get(Taste.SALTY).actualRaw()),
                changedIngredients(baseCalc.gramsByIngredient(), actualCalc.gramsByIngredient()),
                List.copyOf(excluded));
    }

    private SideCalc calcSide(SideInput side) {
        Map<Taste, BigDecimal> raw = new EnumMap<>(Taste.class);
        Map<String, BigDecimal> grams = new LinkedHashMap<>();
        List<String> excluded = new ArrayList<>();

        for (SeasoningUse use : side.uses()) {
            Optional<BigDecimal> g = unitConversionService.toGrams(use);
            if (g.isEmpty() || use.profile() == null
                    || use.profile().coefficientPerTbsp() == null
                    || use.profile().coefficientPerTbsp().isEmpty()
                    || use.profile().gramsPerTbsp() == null) {
                // 환산값이나 계수가 없는 재료는 조용히 버리지 않고 제외 목록에 남긴다.
                if (!excluded.contains(use.ingredientName())) {
                    excluded.add(use.ingredientName());
                }
                continue;
            }
            grams.merge(use.ingredientName(), g.get(), BigDecimal::add);
            BigDecimal gramsPerTbsp = use.profile().gramsPerTbsp();
            for (Map.Entry<Taste, BigDecimal> e : use.profile().coefficientPerTbsp().entrySet()) {
                // 1g 계수 도출: 원본 계수(큰술 기준) / 큰술 환산 g. 스케일 10, HALF_UP.
                BigDecimal perGram = e.getValue().divide(gramsPerTbsp, DIV_SCALE, RoundingMode.HALF_UP);
                raw.merge(e.getKey(), g.get().multiply(perGram), BigDecimal::add);
            }
        }
        return new SideCalc(raw, grams, excluded);
    }

    private BlockReason blockReason(SideInput base, SideInput actual) {
        if (!SideInput.MAIN_100G.equals(base.denominatorType())
                || !SideInput.MAIN_100G.equals(actual.denominatorType())) {
            return BlockReason.DENOMINATOR_MISMATCH;
        }
        if (base.mainWeightG() == null) {
            return BlockReason.MISSING_MAIN_WEIGHT_BASE;
        }
        if (actual.mainWeightG() == null) {
            return BlockReason.MISSING_MAIN_WEIGHT_ACTUAL;
        }
        return BlockReason.NONE;
    }

    /** MAIN_100G 정규화: 원합산 x 100 / 주재료 중량. 중간 반올림 없음. */
    private BigDecimal normalize(BigDecimal raw, BigDecimal mainWeightG) {
        return raw.multiply(HUNDRED).divide(mainWeightG, DIV_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal ratio(BigDecimal sweet, BigDecimal salty) {
        if (salty == null || salty.signum() == 0) {
            return null;
        }
        return sweet.divide(salty, DIV_SCALE, RoundingMode.HALF_UP);
    }

    /** 증감률은 양수 -> 양수일 때만. (실제-기준)/기준 x 100, 정수 반올림. */
    private Integer changeRate(BigDecimal base, BigDecimal actual) {
        if (notation(base, actual) != ChangeNotation.RATE) {
            return null;
        }
        return actual.subtract(base).multiply(HUNDRED)
                .divide(base, 0, RoundingMode.HALF_UP).intValueExact();
    }

    private ChangeNotation notation(BigDecimal base, BigDecimal actual) {
        boolean baseZero = base.signum() == 0;
        boolean actualZero = actual.signum() == 0;
        if (baseZero && actualZero) {
            return ChangeNotation.UNCHANGED_ZERO;
        }
        if (baseZero) {
            return ChangeNotation.ADDED;
        }
        if (actualZero) {
            return ChangeNotation.VANISHED;
        }
        return ChangeNotation.RATE;
    }

    private List<String> changedIngredients(Map<String, BigDecimal> base, Map<String, BigDecimal> actual) {
        List<String> changed = new ArrayList<>();
        for (String name : base.keySet()) {
            BigDecimal a = actual.get(name);
            if (a == null || base.get(name).compareTo(a) != 0) {
                changed.add(name);
            }
        }
        for (String name : actual.keySet()) {
            if (!base.containsKey(name)) {
                changed.add(name);
            }
        }
        return changed;
    }

    private record SideCalc(Map<Taste, BigDecimal> raw,
                            Map<String, BigDecimal> gramsByIngredient,
                            List<String> excluded) {
    }
}
