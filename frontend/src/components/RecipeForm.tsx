import { useEffect, useRef, useState } from 'react'
import { api } from '../lib/api'
import { ALL_UNITS, CATEGORY_LABEL, CATEGORY_OPTIONS, UNIT_LABEL } from '../lib/labels'
import type {
  AutocompleteItem,
  IngredientInput,
  IngredientMasterDetail,
  StepInput,
  VersionDetail,
} from '../lib/types'
import { FormError } from './States'
import IngredientAutocomplete from './IngredientAutocomplete'

export interface RecipeFormInitialIngredient {
  ingredientId: number
  ingredientName: string
  quantity: number | null
  unit: string | null
  isMain: boolean
}

export interface RecipeFormInitial {
  category?: string
  mainWeightG?: number | null
  servingCount?: number | null
  ingredients?: RecipeFormInitialIngredient[]
  steps?: string[]
}

export interface RecipeFormValue {
  category: string
  mainIngredientId: number | null
  mainWeightG: number | null
  servingCount: number | null
  ingredients: IngredientInput[]
  steps: StepInput[]
}

interface Props {
  initial?: RecipeFormInitial
  submitLabel: string
  submitting?: boolean
  onSubmit: (value: RecipeFormValue) => void
}

/** VersionDetail(상세 응답)을 폼 초기값으로 변환한다. SC-09/SC-10 공용. */
export function versionToFormInitial(version: VersionDetail): RecipeFormInitial {
  return {
    category: version.category,
    mainWeightG: version.mainWeightG,
    servingCount: version.servingCount,
    ingredients: [...version.ingredients]
      .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
      .map((ing) => ({
        ingredientId: ing.ingredientId,
        ingredientName: ing.ingredientName,
        quantity: ing.quantity,
        unit: ing.unit,
        isMain: ing.isMain ?? (version.mainIngredientId != null && ing.ingredientId === version.mainIngredientId),
      })),
    steps: [...version.steps].sort((a, b) => a.stepNo - b.stepNo).map((s) => s.content),
  }
}

interface RowState {
  key: number
  ingredientId: number
  ingredientName: string
  quantity: string
  unit: string | null
  isMain: boolean
  convertibleUnits: string[]
}

function parseNumberInput(raw: string): number | null {
  const trimmed = raw.trim()
  if (!trimmed) return null
  const n = Number(trimmed)
  return Number.isFinite(n) ? n : null
}

function isInvalidNumberInput(raw: string): boolean {
  const trimmed = raw.trim()
  if (!trimmed) return false
  return !Number.isFinite(Number(trimmed))
}

/**
 * 레시피 내용 입력 폼 (SC-07 직접 등록 / SC-09 구조화 / SC-10 개정 공용).
 * - 재료는 IngredientAutocomplete로 선택해서만 추가할 수 있다 (빈 행 추가 불가).
 * - 단위 select는 그 재료의 convertibleUnits로 제한한다. 초기 행은 마운트 시
 *   GET /ingredients/{id}로 단위 목록을 채우고, 실패하면 ALL_UNITS를 쓴다.
 * - 주재료는 행 중 1개만 지정할 수 있고, 그 재료가 mainIngredientId가 된다.
 */
export default function RecipeForm({ initial, submitLabel, submitting, onSubmit }: Props) {
  const keySeqRef = useRef(0)
  const nextKey = () => {
    keySeqRef.current += 1
    return keySeqRef.current
  }

  const [category, setCategory] = useState<string>(initial?.category ?? 'STIR_FRY_GRILL')
  const [mainWeightG, setMainWeightG] = useState<string>(
    initial?.mainWeightG != null ? String(initial.mainWeightG) : '',
  )
  const [servingCount, setServingCount] = useState<string>(
    initial?.servingCount != null ? String(initial.servingCount) : '',
  )
  const [rows, setRows] = useState<RowState[]>(() =>
    (initial?.ingredients ?? []).map((ing) => ({
      key: (keySeqRef.current += 1),
      ingredientId: ing.ingredientId,
      ingredientName: ing.ingredientName,
      quantity: ing.quantity != null ? String(ing.quantity) : '',
      unit: ing.unit,
      isMain: ing.isMain,
      convertibleUnits: [...ALL_UNITS],
    })),
  )
  const [steps, setSteps] = useState<string[]>(() =>
    initial?.steps && initial.steps.length > 0 ? [...initial.steps] : [''],
  )
  const [formError, setFormError] = useState<string | null>(null)

  // 초기 행의 단위 목록을 재료 상세로 채운다 (실패 시 ALL_UNITS 유지가 폴백).
  const initialRowsRef = useRef(rows)
  useEffect(() => {
    let cancelled = false
    initialRowsRef.current.forEach((row) => {
      void api
        .get<IngredientMasterDetail>(`/ingredients/${row.ingredientId}`)
        .then((detail) => {
          if (cancelled) return
          const units = detail.convertibleUnits.length > 0 ? detail.convertibleUnits : [...ALL_UNITS]
          setRows((prev) =>
            prev.map((r) =>
              r.key === row.key
                ? {
                    ...r,
                    convertibleUnits: units,
                    unit: r.unit && units.includes(r.unit) ? r.unit : (units[0] ?? r.unit),
                  }
                : r,
            ),
          )
        })
        .catch(() => {
          // 상세 조회 실패 시 ALL_UNITS 폴백을 그대로 쓴다.
        })
    })
    return () => {
      cancelled = true
    }
    // 마운트 시 1회만 실행한다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  function addIngredient(item: AutocompleteItem, detail: IngredientMasterDetail) {
    const units = detail.convertibleUnits.length > 0 ? detail.convertibleUnits : [...ALL_UNITS]
    setRows((prev) => [
      ...prev,
      {
        key: nextKey(),
        ingredientId: item.id,
        ingredientName: item.name,
        quantity: '',
        unit: units[0] ?? null,
        // 아직 주재료가 없으면 처음 추가한 재료를 주재료로 둔다 (사용자가 바꿀 수 있다).
        isMain: !prev.some((r) => r.isMain),
        convertibleUnits: units,
      },
    ])
    setFormError(null)
  }

  function updateRow(key: number, patch: Partial<RowState>) {
    setRows((prev) => prev.map((r) => (r.key === key ? { ...r, ...patch } : r)))
  }

  function setMainRow(key: number) {
    setRows((prev) => prev.map((r) => ({ ...r, isMain: r.key === key })))
  }

  function removeRow(key: number) {
    setRows((prev) => prev.filter((r) => r.key !== key))
  }

  function updateStep(index: number, value: string) {
    setSteps((prev) => prev.map((s, i) => (i === index ? value : s)))
  }

  function addStep() {
    setSteps((prev) => [...prev, ''])
  }

  function removeStep(index: number) {
    setSteps((prev) => prev.filter((_, i) => i !== index))
  }

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    if (rows.length === 0) {
      setFormError('재료를 1개 이상 추가해 주세요.')
      return
    }
    if (rows.some((r) => isInvalidNumberInput(r.quantity))) {
      setFormError('재료 수량은 숫자로 입력해 주세요.')
      return
    }
    if (isInvalidNumberInput(mainWeightG)) {
      setFormError('주재료 중량은 숫자로 입력해 주세요.')
      return
    }
    if (isInvalidNumberInput(servingCount)) {
      setFormError('인분은 숫자로 입력해 주세요.')
      return
    }
    setFormError(null)
    const mainRow = rows.find((r) => r.isMain) ?? null
    onSubmit({
      category,
      mainIngredientId: mainRow ? mainRow.ingredientId : null,
      mainWeightG: parseNumberInput(mainWeightG),
      servingCount: parseNumberInput(servingCount),
      ingredients: rows.map((r, i) => ({
        ingredientId: r.ingredientId,
        quantity: parseNumberInput(r.quantity),
        unit: r.unit,
        isMain: r.isMain,
        sortOrder: i + 1,
      })),
      steps: steps
        .map((s) => s.trim())
        .filter((s) => s.length > 0)
        .map((content, i) => ({ stepNo: i + 1, content })),
    })
  }

  const isStirFryGrill = category === 'STIR_FRY_GRILL'

  return (
    <form onSubmit={handleSubmit}>
      <div className="field">
        <label htmlFor="recipe-form-category">카테고리</label>
        <select
          id="recipe-form-category"
          value={category}
          onChange={(e) => setCategory(e.target.value)}
        >
          {CATEGORY_OPTIONS.map((c) => (
            <option key={c} value={c}>
              {CATEGORY_LABEL[c]}
            </option>
          ))}
        </select>
      </div>

      <div className="field">
        <label htmlFor="recipe-form-main-weight">
          주재료 중량 (g)
          {isStirFryGrill && <span className="required"> *</span>}
        </label>
        <input
          id="recipe-form-main-weight"
          type="number"
          min="0"
          step="any"
          value={mainWeightG}
          onChange={(e) => setMainWeightG(e.target.value)}
          placeholder="예: 300"
        />
        {isStirFryGrill && (
          <p className="hint">볶음·구이는 맛 분석을 위해 주재료 중량이 필요합니다. 비워도 저장은 됩니다.</p>
        )}
      </div>

      <div className="field">
        <label htmlFor="recipe-form-serving">인분</label>
        <input
          id="recipe-form-serving"
          type="number"
          min="0"
          step="1"
          value={servingCount}
          onChange={(e) => setServingCount(e.target.value)}
          placeholder="예: 2"
        />
      </div>

      <div className="field">
        <label>재료 추가</label>
        <IngredientAutocomplete onSelect={addIngredient} placeholder="재료 이름으로 검색해 추가" />
        <p className="hint">재료를 검색해서 선택해야 추가됩니다. 행마다 하나를 주재료로 지정해 주세요.</p>
      </div>

      {rows.map((row) => (
        <div className="ingredient-row" key={row.key}>
          <div>
            <div>
              <strong>{row.ingredientName}</strong>
            </div>
            <button
              type="button"
              className={row.isMain ? 'btn small primary' : 'btn small'}
              onClick={() => setMainRow(row.key)}
            >
              {row.isMain ? '주재료' : '주재료로 지정'}
            </button>
          </div>
          <input
            type="number"
            min="0"
            step="any"
            value={row.quantity}
            onChange={(e) => updateRow(row.key, { quantity: e.target.value })}
            placeholder="수량"
            aria-label={`${row.ingredientName} 수량`}
          />
          <select
            value={row.unit ?? ''}
            onChange={(e) => updateRow(row.key, { unit: e.target.value || null })}
            aria-label={`${row.ingredientName} 단위`}
          >
            <option value="">단위 선택</option>
            {row.convertibleUnits.map((u) => (
              <option key={u} value={u}>
                {UNIT_LABEL[u] ?? u}
              </option>
            ))}
          </select>
          <button type="button" className="btn small danger remove" onClick={() => removeRow(row.key)}>
            삭제
          </button>
        </div>
      ))}

      <div className="field">
        <label>조리 순서</label>
        {steps.map((step, i) => (
          <div className="step-row" key={i}>
            <span className="step-no">{i + 1}</span>
            <textarea
              value={step}
              onChange={(e) => updateStep(i, e.target.value)}
              placeholder="조리 순서를 입력하세요"
              aria-label={`조리 순서 ${i + 1}`}
            />
            <button type="button" className="btn small danger" onClick={() => removeStep(i)}>
              삭제
            </button>
          </div>
        ))}
        <button type="button" className="btn small" onClick={addStep}>
          순서 추가
        </button>
      </div>

      <FormError message={formError} />
      <button type="submit" className="btn primary block" disabled={submitting}>
        {submitting ? '저장 중…' : submitLabel}
      </button>
    </form>
  )
}
