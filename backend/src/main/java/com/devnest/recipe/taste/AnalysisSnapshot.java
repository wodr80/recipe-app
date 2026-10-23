package com.devnest.recipe.taste;

import com.devnest.recipe.cooking.CookingLog;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * analysis_snapshot 테이블. created_at만 있다. 분석 결과는 append-only 스냅샷으로 박제한다.
 * denominator_type은 DDL에 CHECK가 없어 허용값 Set 상수를 두지 않는다.
 */
@Entity
@Table(name = "analysis_snapshot")
@EntityListeners(AuditingEntityListener.class)
public class AnalysisSnapshot {

    public static final Set<String> BLOCK_REASONS = Set.of(
            "NONE", "MISSING_MAIN_WEIGHT_BASE", "MISSING_MAIN_WEIGHT_ACTUAL", "DENOMINATOR_MISMATCH");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cooking_log_id", nullable = false)
    private CookingLog cookingLog;

    @Column(name = "coefficient_set_version", nullable = false)
    private Integer coefficientSetVersion;

    @Column(name = "conversion_version", nullable = false)
    private Integer conversionVersion;

    @Column(name = "formula_version", nullable = false, length = 20)
    private String formulaVersion;

    @Column(name = "denominator_type", nullable = false, length = 30)
    private String denominatorType;

    @Column(name = "denominator_base_g", precision = 12, scale = 2)
    private BigDecimal denominatorBaseG;

    @Column(name = "denominator_actual_g", precision = 12, scale = 2)
    private BigDecimal denominatorActualG;

    @Column(name = "normalized", nullable = false)
    private Boolean normalized = false;

    @Column(name = "block_reason", nullable = false, length = 40)
    private String blockReason = "NONE";

    @Column(name = "excluded_ingredients", columnDefinition = "json")
    private String excludedIngredients;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AnalysisSnapshot() {
    }

    public AnalysisSnapshot(CookingLog cookingLog, Integer coefficientSetVersion, Integer conversionVersion,
                            String formulaVersion, String denominatorType, BigDecimal denominatorBaseG,
                            BigDecimal denominatorActualG, Boolean normalized, String blockReason,
                            String excludedIngredients) {
        this.cookingLog = cookingLog;
        this.coefficientSetVersion = coefficientSetVersion;
        this.conversionVersion = conversionVersion;
        this.formulaVersion = formulaVersion;
        this.denominatorType = denominatorType;
        this.denominatorBaseG = denominatorBaseG;
        this.denominatorActualG = denominatorActualG;
        this.normalized = normalized;
        this.blockReason = blockReason;
        this.excludedIngredients = excludedIngredients;
    }

    public Long getId() { return id; }
    public CookingLog getCookingLog() { return cookingLog; }
    public void setCookingLog(CookingLog cookingLog) { this.cookingLog = cookingLog; }
    public Integer getCoefficientSetVersion() { return coefficientSetVersion; }
    public void setCoefficientSetVersion(Integer coefficientSetVersion) { this.coefficientSetVersion = coefficientSetVersion; }
    public Integer getConversionVersion() { return conversionVersion; }
    public void setConversionVersion(Integer conversionVersion) { this.conversionVersion = conversionVersion; }
    public String getFormulaVersion() { return formulaVersion; }
    public void setFormulaVersion(String formulaVersion) { this.formulaVersion = formulaVersion; }
    public String getDenominatorType() { return denominatorType; }
    public void setDenominatorType(String denominatorType) { this.denominatorType = denominatorType; }
    public BigDecimal getDenominatorBaseG() { return denominatorBaseG; }
    public void setDenominatorBaseG(BigDecimal denominatorBaseG) { this.denominatorBaseG = denominatorBaseG; }
    public BigDecimal getDenominatorActualG() { return denominatorActualG; }
    public void setDenominatorActualG(BigDecimal denominatorActualG) { this.denominatorActualG = denominatorActualG; }
    public Boolean getNormalized() { return normalized; }
    public void setNormalized(Boolean normalized) { this.normalized = normalized; }
    public String getBlockReason() { return blockReason; }
    public void setBlockReason(String blockReason) { this.blockReason = blockReason; }
    public String getExcludedIngredients() { return excludedIngredients; }
    public void setExcludedIngredients(String excludedIngredients) { this.excludedIngredients = excludedIngredients; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
