package com.devnest.recipe.taste;

/** 맛 점수 변화 표기 규칙 (기준 0 처리 포함). */
public enum ChangeNotation {
    /** 양수 -> 양수: 증감률 표시 */
    RATE,
    /** 0 -> 양수: '기준에 없던 맛이 추가됨 (0 -> 점수)', 증감률 없음 */
    ADDED,
    /** 양수 -> 0: '기준에 있던 맛이 사라짐 (점수 -> 0)', 증감률 없음 */
    VANISHED,
    /** 0 -> 0: 변화 없음, 증감률 없음 */
    UNCHANGED_ZERO
}
