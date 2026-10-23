import { useEffect, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError, newIdempotencyKey } from '../lib/api'
import type {
  AutocompleteItem,
  IngredientMasterDetail,
  LogResponse,
  RecipeDetailResponse,
  VersionDetail,
} from '../lib/types'
import { ALL_UNITS, UNIT_LABEL, stepForUnit } from '../lib/labels'
import { fromLocalInputValue, toLocalInputValue } from '../lib/format'
import type { CookDraft, CookDraftIngredient } from '../lib/local'
import { clearCookDraft, loadCookDraft, saveCookDraft } from '../lib/local'
import { EmptyState, ErrorState, FormError, LoadingBlock } from '../components/States'
import IngredientAutocomplete from '../components/IngredientAutocomplete'

// SC-11 조리 입력.
// - 기준 버전: READY면 currentVersion, DRAFT면 draftVersion을 기본값으로 복사해 시작한다.
// - 입력이 바뀌면 로컬 초안으로 자동 저장하고, 멱등 키는 초안당 1회만 발급해 유지한다.

interface FormState {
  cookedAt: string
  mainWeight: string
  memo: string
  ingredients: CookDraftIngredient[]
}

function baseVersionOf(recipe: RecipeDetailResponse): VersionDetail | null {
  if (recipe.status === 'READY') return recipe.currentVersion
  if (recipe.status === 'DRAFT') return recipe.draftVersion
  return null
}

function baseForm(version: VersionDetail): FormState {
  const sorted = [...(version.ingredients ?? [])].sort(
    (a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0),
  )
  return {
    cookedAt: toLocalInputValue(new Date()),
    mainWeight: version.mainWeightG !== null && version.mainWeightG !== undefined ? String(version.mainWeightG) : '',
    memo: '',
    ingredients: sorted.map((ing) => ({
      ingredientId: ing.ingredientId,
      ingredientName: ing.ingredientName,
      quantity: ing.quantity,
      unit: ing.unit,
      used: true,
      isAdded: false,
    })),
  }
}

function formFromDraft(draft: CookDraft): FormState {
  return {
    cookedAt: draft.cookedAt,
    mainWeight:
      draft.mainWeightGActual !== null && draft.mainWeightGActual !== undefined
        ? String(draft.mainWeightGActual)
        : '',
    memo: draft.memo ?? '',
    ingredients: draft.ingredients.map((ing) => ({ ...ing })),
  }
}

interface SubmitError {
  code: string
  message: string
}

export default function Cook() {
  const params = useParams()
  const navigate = useNavigate()
  const recipeId = Number(params.id)

  const [recipe, setRecipe] = useState<RecipeDetailResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)

  const [form, setForm] = useState<FormState | null>(null)
  const [idempotencyKey, setIdempotencyKey] = useState<string>(() => newIdempotencyKey())
  const [pendingDraft, setPendingDraft] = useState<CookDraft | null>(null)
  const [showDraftBanner, setShowDraftBanner] = useState(false)
  // 배너가 떠 있는 동안(이어쓰기/버리기 미결정)에는 자동저장으로 기존 초안을 덮지 않는다.
  const [draftDecided, setDraftDecided] = useState(true)

  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState<SubmitError | null>(null)

  const dirtyRef = useRef(false)
  const baseVersionRef = useRef<VersionDetail | null>(null)

  const load = async () => {
    setLoading(true)
    setLoadError(null)
    try {
      const data = await api.get<RecipeDetailResponse>(`/recipes/${recipeId}`)
      setRecipe(data)
      if (data.status === 'URL_ONLY') return
      const version = baseVersionOf(data)
      baseVersionRef.current = version
      if (!version) return
      const existing = loadCookDraft(recipeId)
      setForm(baseForm(version))
      dirtyRef.current = false
      if (existing) {
        setPendingDraft(existing)
        setShowDraftBanner(true)
        setDraftDecided(false)
        // 새 입력용 키는 따로 발급해 두고, 이어쓰기를 고르면 초안 키로 교체한다.
        setIdempotencyKey(newIdempotencyKey())
      } else {
        setPendingDraft(null)
        setShowDraftBanner(false)
        setDraftDecided(true)
        setIdempotencyKey(newIdempotencyKey())
      }
    } catch (e) {
      setLoadError(e instanceof ApiError ? e.message : '레시피를 불러오지 못했습니다.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (!Number.isFinite(recipeId)) {
      setLoading(false)
      setLoadError('레시피 주소가 올바르지 않습니다.')
      return
    }
    void load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [recipeId])

  // 입력 변경 시 로컬 초안 자동 저장
  useEffect(() => {
    if (!form || !dirtyRef.current || !draftDecided) return
    if (!recipe) return
    saveCookDraft({
      recipeId,
      recipeVersionId: recipe.currentVersionId ?? 0,
      idempotencyKey,
      cookedAt: form.cookedAt,
      mainWeightGActual: form.mainWeight.trim() === '' ? null : Number(form.mainWeight),
      memo: form.memo,
      ingredients: form.ingredients,
      updatedAt: Date.now(),
    })
  }, [form, idempotencyKey, draftDecided, recipe, recipeId])

  const updateForm = (next: FormState) => {
    dirtyRef.current = true
    setSubmitError(null)
    setForm(next)
  }

  const applyDraft = () => {
    if (!pendingDraft) return
    dirtyRef.current = false
    setForm(formFromDraft(pendingDraft))
    setIdempotencyKey(pendingDraft.idempotencyKey)
    setShowDraftBanner(false)
    setDraftDecided(true)
  }

  const discardDraft = () => {
    clearCookDraft(recipeId)
    setPendingDraft(null)
    setShowDraftBanner(false)
    setDraftDecided(true)
    dirtyRef.current = false
    setIdempotencyKey(newIdempotencyKey())
    if (baseVersionRef.current) setForm(baseForm(baseVersionRef.current))
  }

  const updateIngredient = (index: number, patch: Partial<CookDraftIngredient>) => {
    if (!form) return
    const ingredients = form.ingredients.map((ing, i) => (i === index ? { ...ing, ...patch } : ing))
    updateForm({ ...form, ingredients })
  }

  const stepQuantity = (index: number, dir: 1 | -1) => {
    if (!form) return
    const ing = form.ingredients[index]
    const step = stepForUnit(ing.unit)
    const current = ing.quantity ?? 0
    const next = Math.round((current + dir * step) * 100) / 100
    updateIngredient(index, { quantity: Math.max(0, next) })
  }

  const addIngredient = (item: AutocompleteItem, detail: IngredientMasterDetail) => {
    if (!form) return
    const existingIdx = form.ingredients.findIndex((ing) => ing.ingredientId === item.id)
    if (existingIdx >= 0) {
      updateIngredient(existingIdx, { used: true })
      return
    }
    updateForm({
      ...form,
      ingredients: [
        ...form.ingredients,
        {
          ingredientId: item.id,
          ingredientName: item.name,
          quantity: null,
          unit: detail.convertibleUnits?.[0] ?? null,
          used: true,
          isAdded: true,
        },
      ],
    })
  }

  const submit = async () => {
    if (!recipe || !form || submitting) return
    if (!form.cookedAt) {
      setSubmitError({ code: 'VALIDATION', message: '조리 일시를 입력해 주세요.' })
      return
    }
    const ingredients = form.ingredients
      .filter((ing) => ing.used)
      .map((ing, idx) => ({
        ingredientId: ing.ingredientId,
        quantity: ing.quantity,
        unit: ing.unit,
        sortOrder: idx + 1,
      }))
    const common = {
      cookedAt: fromLocalInputValue(form.cookedAt),
      mainWeightGActual: form.mainWeight.trim() === '' ? null : Number(form.mainWeight),
      ingredients,
      memo: form.memo,
    }
    const headers = { 'Idempotency-Key': idempotencyKey }

    setSubmitting(true)
    setSubmitError(null)
    try {
      let created: LogResponse
      if (recipe.status === 'READY') {
        if (recipe.currentVersionId === null || recipe.currentVersionId === undefined) {
          setSubmitError({ code: 'VALIDATION', message: '기준 버전 정보를 찾을 수 없습니다.' })
          return
        }
        created = await api.post<LogResponse>(
          '/cooking-logs',
          { recipeId, recipeVersionId: recipe.currentVersionId, ...common },
          headers,
        )
      } else if (recipe.status === 'DRAFT') {
        created = await api.post<LogResponse>(`/recipes/${recipeId}/confirm-and-cook`, common, headers)
      } else {
        return
      }
      dirtyRef.current = false
      clearCookDraft(recipeId)
      navigate(`/logs/${created.id}/analysis`)
    } catch (e) {
      if (e instanceof ApiError) {
        setSubmitError({ code: e.code, message: e.message })
      } else {
        setSubmitError({ code: 'UNKNOWN', message: '조리 기록 저장에 실패했습니다.' })
      }
      // 입력과 로컬 초안, 멱등 키는 모든 실패에서 보존한다 (재시도 시 같은 키 유지).
    } finally {
      setSubmitting(false)
    }
  }

  if (loading) return <LoadingBlock />
  if (loadError) return <ErrorState message={loadError} onRetry={() => void load()} />
  if (!recipe) return <EmptyState message="레시피를 찾을 수 없습니다." />

  if (recipe.status === 'URL_ONLY') {
    return (
      <div className="page">
        <h1>{recipe.title}</h1>
        <EmptyState
          message="구조화가 먼저 필요합니다. 레시피를 구조화한 뒤 조리를 기록할 수 있습니다."
          actionLabel="레시피 상세로 돌아가기"
          onAction={() => navigate(`/recipes/${recipeId}`)}
        />
      </div>
    )
  }

  if (!form) {
    return (
      <div className="page">
        <h1>{recipe.title}</h1>
        <EmptyState message="기준 버전이 없어 조리를 기록할 수 없습니다." />
      </div>
    )
  }

  const mainWeightEmpty = form.mainWeight.trim() === ''

  return (
    <div className="page">
      <div className="page-head">
        <h1>조리 기록</h1>
        <button type="button" className="btn" onClick={() => navigate(`/recipes/${recipeId}/cook-mode`)}>
          요리 모드로 보기
        </button>
      </div>
      <p className="muted">{recipe.title}</p>

      {showDraftBanner && pendingDraft && (
        <div className="block-notice" role="note">
          <p>작성 중인 조리 기록이 있습니다.</p>
          <div className="row">
            <button type="button" className="btn small primary" onClick={applyDraft}>
              이어쓰기
            </button>
            <button type="button" className="btn small" onClick={discardDraft}>
              버리기
            </button>
          </div>
        </div>
      )}

      <form
        onSubmit={(e) => {
          e.preventDefault()
          void submit()
        }}
      >
        <div className="field">
          <label htmlFor="cooked-at">조리 일시</label>
          <input
            id="cooked-at"
            type="datetime-local"
            value={form.cookedAt}
            onChange={(e) => updateForm({ ...form, cookedAt: e.target.value })}
          />
        </div>

        <div className="field">
          <label htmlFor="main-weight">주재료 실제 중량 (g)</label>
          <input
            id="main-weight"
            type="number"
            min="0"
            step="any"
            value={form.mainWeight}
            onChange={(e) => updateForm({ ...form, mainWeight: e.target.value })}
            placeholder="예: 300"
          />
          {mainWeightEmpty && (
            <p className="hint">중량을 비우면 점수 비교 없이 비율만 보여줍니다</p>
          )}
        </div>

        <h2>실제 사용한 재료</h2>
        <div>
          {form.ingredients.map((ing, idx) => (
            <div key={`${ing.ingredientId}-${idx}`} className={ing.used ? 'cook-row' : 'cook-row unused'}>
              <div className="row between">
                <strong>{ing.ingredientName}</strong>
                {ing.isAdded && <span className="badge gray">추가</span>}
              </div>
              <div className="row wrap" style={{ marginTop: 8 }}>
                <div className="stepper">
                  <button type="button" aria-label="수량 감소" onClick={() => stepQuantity(idx, -1)}>
                    −
                  </button>
                  <input
                    type="number"
                    step="any"
                    min="0"
                    aria-label={`${ing.ingredientName} 수량`}
                    value={ing.quantity === null || ing.quantity === undefined ? '' : ing.quantity}
                    onChange={(e) => {
                      const v = e.target.value
                      updateIngredient(idx, { quantity: v === '' ? null : Number(v) })
                    }}
                  />
                  <button type="button" aria-label="수량 증가" onClick={() => stepQuantity(idx, 1)}>
                    +
                  </button>
                </div>
                <select
                  aria-label={`${ing.ingredientName} 단위`}
                  value={ing.unit ?? ''}
                  onChange={(e) => updateIngredient(idx, { unit: e.target.value || null })}
                  style={{ width: 110 }}
                >
                  <option value="">단위 없음</option>
                  {ALL_UNITS.map((u) => (
                    <option key={u} value={u}>
                      {UNIT_LABEL[u] ?? u}
                    </option>
                  ))}
                </select>
                <label className="row" style={{ fontWeight: 400 }}>
                  <input
                    type="checkbox"
                    checked={!ing.used}
                    onChange={(e) => updateIngredient(idx, { used: !e.target.checked })}
                  />
                  사용 안 함
                </label>
              </div>
            </div>
          ))}
        </div>

        <h3>기준에 없던 조미료 추가</h3>
        <IngredientAutocomplete onSelect={addIngredient} placeholder="조미료 이름 검색" />

        <div className="field" style={{ marginTop: 16 }}>
          <label htmlFor="cook-memo">메모</label>
          <textarea
            id="cook-memo"
            value={form.memo}
            onChange={(e) => updateForm({ ...form, memo: e.target.value })}
          />
        </div>

        {submitError && submitError.code === 'RECIPE_NOT_READY' && (
          <div className="form-error" role="alert">
            <p>기준 레시피 상태가 바뀌었습니다. 입력 내용은 이 기기에 보존됩니다.</p>
            <button type="button" className="btn" onClick={() => navigate(`/recipes/${recipeId}`)}>
              레시피 상세로
            </button>
          </div>
        )}
        {submitError && submitError.code === 'MAIN_WEIGHT_REQUIRED' && (
          <div className="form-error" role="alert">
            <p>기준 레시피에 주재료 중량이 없어 확정할 수 없습니다.</p>
            <button
              type="button"
              className="btn"
              onClick={() => navigate(`/recipes/${recipeId}/structure`)}
            >
              기준 수정하러 가기
            </button>
          </div>
        )}
        {submitError && submitError.code === 'VERSION_CREATE_CONFLICT' && (
          <FormError message="동시 수정이 있었습니다. 다시 시도해 주세요. 입력 내용은 보존됩니다." />
        )}
        {submitError && submitError.code === 'NETWORK_ERROR' && (
          <div className="form-error" role="alert">
            <p>{submitError.message}</p>
            <button type="button" className="btn" disabled={submitting} onClick={() => void submit()}>
              다시 시도
            </button>
          </div>
        )}
        {submitError &&
          !['RECIPE_NOT_READY', 'MAIN_WEIGHT_REQUIRED', 'VERSION_CREATE_CONFLICT', 'NETWORK_ERROR'].includes(
            submitError.code,
          ) && <FormError message={submitError.message} />}

        <button type="submit" className="btn primary block" disabled={submitting} style={{ marginTop: 16 }}>
          {submitting ? '저장 중…' : '조리 완료하고 분석 보기'}
        </button>
      </form>
    </div>
  )
}
