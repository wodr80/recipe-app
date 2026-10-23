// 백엔드 DTO와 1:1로 맞춘 타입 (상세 설계 2단계 API 명세 기준).
// BigDecimal은 JSON 숫자로 오므로 number로 받는다.

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  expiresInSec: number
}

export interface SignupResponse {
  id: number
  email: string
  displayName: string
  createdAt: string
}

export interface MeResponse {
  id: number
  displayName: string
  email: string
  createdAt: string
}

export interface SummaryResponse {
  recipeCount: number
  cookingLogCount: number
  recipeCountByStatus: Record<string, number>
}

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export type RecipeStatus = 'URL_ONLY' | 'DRAFT' | 'READY'

export interface RecipeResponse {
  id: number
  title: string
  sourceType: string | null
  sourceUrl: string | null
  status: RecipeStatus
  visibility: string | null
  currentVersionId: number | null
  currentVersionNo: number | null
  lockVersion: number
  tags: string[]
  needsStructuring: boolean | null
  createdAt: string
  updatedAt: string
}

export interface IngredientDetail {
  id: number
  ingredientId: number
  ingredientName: string
  quantity: number | null
  unit: string | null
  originalText: string | null
  isMain: boolean | null
  sortOrder: number | null
  standardG: number | null
}

export interface StepDetail {
  id: number
  stepNo: number
  content: string
}

export interface VersionDetail {
  versionNo: number
  category: string
  denominatorType: string | null
  mainIngredientId: number | null
  mainWeightG: number | null
  servingCount: number | null
  confirmedAt: string | null
  ingredients: IngredientDetail[]
  steps: StepDetail[]
}

export interface RecipeDetailResponse extends RecipeResponse {
  currentVersion: VersionDetail | null
  draftVersion: VersionDetail | null
  unconvertibleIngredientIds: number[] | null
}

export interface VersionSummary {
  versionNo: number
  confirmedAt: string | null
  category: string
  mainWeightG: number | null
}

export interface IngredientInput {
  ingredientId: number
  quantity: number | null
  unit: string | null
  originalText?: string | null
  isMain?: boolean | null
  sortOrder?: number | null
}

export interface StepInput {
  stepNo: number
  content: string
}

export interface RecipeCreateRequest {
  title: string
  category: string
  mainIngredientId?: number | null
  mainWeightG?: number | null
  servingCount?: number | null
  sourceType?: string | null
  sourceUrl?: string | null
  visibility?: string | null
  ingredients?: IngredientInput[]
  steps?: StepInput[]
  tags?: string[]
}

/** PUT /recipes/{id}/draft 본문 (초안 버전 upsert). */
export interface DraftSaveRequest {
  lockVersion: number
  category: string
  mainIngredientId?: number | null
  mainWeightG?: number | null
  servingCount?: number | null
  ingredients?: IngredientInput[]
  steps?: StepInput[]
}

export interface RecipeVersionCreateRequest {
  lockVersion: number
  category: string
  mainIngredientId?: number | null
  mainWeightG?: number | null
  servingCount?: number | null
  ingredients?: IngredientInput[]
  steps?: StepInput[]
}

// ---------- 조리 기록 ----------

export interface LogIngredientInput {
  ingredientId: number
  quantity: number | null
  unit: string | null
  sortOrder?: number | null
}

export interface LogIngredientDetail {
  id: number
  ingredientId: number
  ingredientName: string
  quantity: number | null
  unit: string | null
  standardG: number | null
  sortOrder: number | null
}

export interface SnapshotTaste {
  taste: string
  baseScore: number | null
  actualScore: number | null
}

export interface TasteRatio {
  pair: string
  base: number | null
  actual: number | null
}

export interface ChangedIngredient {
  name: string
  baseQty: string
  actualQty: string
}

/** CookingLog 상세에 실리는 최신 스냅샷 요약. 점수는 원 정밀도이므로 표시할 때 클라이언트에서 소수 1자리로 포맷한다. */
export interface SnapshotSummary {
  id: number
  normalized: boolean
  blockReason: string | null
  tastes: SnapshotTaste[]
  tasteRatios: TasteRatio[]
  changedIngredients: ChangedIngredient[]
  coefficientSetVersion: number | null
  conversionVersion: number | null
  formulaVersion: string | null
  excludedIngredients: string[]
  createdAt: string
}

export interface LogResponse {
  id: number
  recipeId: number
  recipeVersionId: number
  recipeVersionNo: number | null
  cookedAt: string
  mainWeightGActual: number | null
  memo: string | null
  latestSnapshotId: number | null
  lockVersion: number
  ingredients: LogIngredientDetail[]
  latestSnapshot: SnapshotSummary | null
  createdAt: string
  updatedAt: string
}

export interface EvaluationItem {
  taste: string
  verdict: string
}

export interface EvaluationResponse {
  cookingLogId: number
  taste: string
  verdict: string
  evaluations: EvaluationItem[]
}

// ---------- 분석 (TasteAnalysis) ----------

/** 분석 응답의 맛 항목. 점수·증감률은 서버가 표시 규칙대로 반올림해 내려준다. 그대로 표시한다. */
export interface AnalysisTaste {
  taste: string
  baseScore: number | null
  actualScore: number | null
  changeRatePercent: number | null
  notation: string | null
  display: string | null
}

export interface AnalysisResponse {
  snapshotId: number
  cookingLogId: number
  latest: boolean
  normalized: boolean
  blockReason: string | null
  tastes: AnalysisTaste[]
  tasteRatios: TasteRatio[]
  changedIngredients: ChangedIngredient[]
  coefficientSetVersion: number | null
  conversionVersion: number | null
  formulaVersion: string | null
  excludedIngredients: string[]
  createdAt: string
}

export interface SnapshotSummaryItem {
  snapshotId: number
  latest: boolean
  normalized: boolean
  blockReason: string | null
  coefficientSetVersion: number | null
  conversionVersion: number | null
  formulaVersion: string | null
  createdAt: string
}

export interface FeedbackResponse {
  cookingLogId: number
  snapshotId: number
  helpful: boolean
  createdAt: string
  updatedAt: string
}

// ---------- 재료 ----------

export interface AutocompleteItem {
  id: number
  name: string
  category: string
  isSeasoning: boolean
  isLiquid: boolean
  matchedBy: 'NAME' | 'ALIAS' | string
  matchedAlias: string | null
}

export interface IngredientMasterDetail {
  id: number
  name: string
  category: string
  isSeasoning: boolean
  isLiquid: boolean
  convertibleUnits: string[]
}

export interface SubstituteItem {
  id: number
  name: string
  category: string
  isSeasoning: boolean
  isLiquid: boolean
  note: string | null
}

// ---------- 수집 ----------

export interface CollectionStatusResponse {
  recipeId: number
  sourceType: string | null
  sourceUrl: string | null
  status: RecipeStatus
  needsStructuring: boolean
}
