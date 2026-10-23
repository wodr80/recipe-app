// 코드값 → 표시 문구. 서버 코드를 화면에 그대로 노출하지 않는다.

export const TASTE_LABEL: Record<string, string> = {
  SWEET: '단맛',
  SALTY: '짠맛',
  SOUR: '신맛',
  SPICY: '매운맛',
  UMAMI: '감칠맛',
  BITTER: '쓴맛',
}

export const CATEGORY_LABEL: Record<string, string> = {
  STIR_FRY_GRILL: '볶음·구이',
  SOUP_STEW: '국·찌개',
  RICE_NOODLE: '밥·면',
  OTHER: '기타',
}

export const CATEGORY_OPTIONS = ['STIR_FRY_GRILL', 'SOUP_STEW', 'RICE_NOODLE', 'OTHER'] as const

export const UNIT_LABEL: Record<string, string> = {
  TBSP: '큰술',
  TSP: '작은술',
  G: 'g',
  KG: 'kg',
  ML: 'ml',
  L: 'L',
  PIECE: '개',
  CUP: '컵',
  PINCH: '꼬집',
}

export const ALL_UNITS = ['TBSP', 'TSP', 'G', 'KG', 'ML', 'L', 'PIECE', 'CUP', 'PINCH'] as const

export const STATUS_LABEL: Record<string, string> = {
  URL_ONLY: '구조화 필요',
  DRAFT: '작성 중',
  READY: '확정',
}

export const VERDICT_LABEL: Record<string, string> = {
  WEAKER: '약해짐',
  SIMILAR: '비슷함',
  STRONGER: '강해짐',
}

export const VERDICTS = ['WEAKER', 'SIMILAR', 'STRONGER'] as const

/** 분석 차단 사유 → 한 줄 안내. 차단은 오류가 아니라 제한 상태로 안내한다. */
export const BLOCK_REASON_MESSAGE: Record<string, string> = {
  MISSING_MAIN_WEIGHT_ACTUAL: '실제 주재료 중량이 입력되지 않아 점수 비교 없이 비율만 보여줍니다.',
  MISSING_MAIN_WEIGHT_BASE: '기준 레시피에 주재료 중량이 없어 점수 비교 없이 비율만 보여줍니다.',
  DENOMINATOR_MISMATCH: '기준과 실제의 음식량이 달라 점수 비교 없이 비율만 보여줍니다.',
}

/** 단위별 스테퍼 증감 폭 (SC-11: 큰술 0.5, g 10). 명세에 확정값이 없는 단위는 합리적 기본값을 쓴다. */
export function stepForUnit(unit: string | null | undefined): number {
  switch (unit) {
    case 'TBSP':
    case 'TSP':
      return 0.5
    case 'G':
    case 'ML':
      return 10
    case 'KG':
    case 'L':
      return 0.1
    case 'CUP':
      return 0.25
    default:
      return 1
  }
}
