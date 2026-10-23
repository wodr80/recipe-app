// 클라이언트 로컬 저장 전용 상태 (상세 설계 2단계 확정):
// - 조리 입력 임시 자동저장은 서버가 아니라 로컬 저장소에만 둔다.
// - 요리 모드 세션·복귀 배너, 온보딩 표시 여부도 로컬 플래그로만 관리한다.

const ONBOARDED_KEY = 'recipe.onboarded'

export function isOnboarded(): boolean {
  return localStorage.getItem(ONBOARDED_KEY) === '1'
}

export function markOnboarded(): void {
  localStorage.setItem(ONBOARDED_KEY, '1')
}

// ---------- 조리 입력 로컬 초안 (SC-11) ----------

export interface CookDraftIngredient {
  ingredientId: number
  ingredientName: string
  quantity: number | null
  unit: string | null
  used: boolean
  isAdded: boolean
}

export interface CookDraft {
  recipeId: number
  recipeVersionId: number
  idempotencyKey: string
  cookedAt: string
  mainWeightGActual: number | null
  memo: string
  ingredients: CookDraftIngredient[]
  updatedAt: number
}

const cookDraftKey = (recipeId: number) => `recipe.cookDraft.${recipeId}`

export function loadCookDraft(recipeId: number): CookDraft | null {
  try {
    const raw = localStorage.getItem(cookDraftKey(recipeId))
    return raw ? (JSON.parse(raw) as CookDraft) : null
  } catch {
    return null
  }
}

export function saveCookDraft(draft: CookDraft): void {
  localStorage.setItem(cookDraftKey(draft.recipeId), JSON.stringify({ ...draft, updatedAt: Date.now() }))
}

export function clearCookDraft(recipeId: number): void {
  localStorage.removeItem(cookDraftKey(recipeId))
}

// ---------- 요리 모드 세션 (SC-12 복귀 배너) ----------

export interface CookModeSession {
  recipeId: number
  recipeTitle: string
  stepIndex: number
  startedAt: number
}

const COOK_MODE_KEY = 'recipe.cookMode'

export function loadCookMode(): CookModeSession | null {
  try {
    const raw = sessionStorage.getItem(COOK_MODE_KEY)
    return raw ? (JSON.parse(raw) as CookModeSession) : null
  } catch {
    return null
  }
}

export function saveCookMode(session: CookModeSession): void {
  sessionStorage.setItem(COOK_MODE_KEY, JSON.stringify(session))
}

export function clearCookMode(): void {
  sessionStorage.removeItem(COOK_MODE_KEY)
}
