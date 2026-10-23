package com.devnest.recipe.taste;

/** 정규화 차단 사유. analysis_snapshot.block_reason CHECK 값과 동일하다. */
public enum BlockReason {
    NONE,
    MISSING_MAIN_WEIGHT_BASE,
    MISSING_MAIN_WEIGHT_ACTUAL,
    DENOMINATOR_MISMATCH
}
