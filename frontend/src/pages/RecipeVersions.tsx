import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import { CATEGORY_LABEL, UNIT_LABEL } from '../lib/labels'
import { fmtDateTime, fmtQty } from '../lib/format'
import type { RecipeDetailResponse, VersionDetail, VersionSummary } from '../lib/types'
import RecipeForm, { versionToFormInitial, type RecipeFormValue } from '../components/RecipeForm'
import { EmptyState, ErrorState, FormError, LoadingBlock } from '../components/States'

function VersionDetailView({ version }: { version: VersionDetail }) {
  const ingredients = [...version.ingredients].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
  const steps = [...version.steps].sort((a, b) => a.stepNo - b.stepNo)
  return (
    <div>
      {ingredients.length === 0 ? (
        <p className="muted small">등록된 재료가 없습니다.</p>
      ) : (
        ingredients.map((ing) => (
          <div className="kv" key={ing.id}>
            <span>
              {ing.ingredientName}
              {ing.isMain && (
                <>
                  {' '}
                  <span className="badge">주재료</span>
                </>
              )}
            </span>
            <span>
              {ing.quantity != null
                ? `${fmtQty(ing.quantity)}${ing.unit ? ` ${UNIT_LABEL[ing.unit] ?? ing.unit}` : ''}`
                : (ing.originalText ?? '—')}
            </span>
          </div>
        ))
      )}
      {steps.length > 0 && (
        <>
          <h3>조리 순서</h3>
          {steps.map((step) => (
            <p key={step.id}>
              {step.stepNo}. {step.content}
            </p>
          ))}
        </>
      )}
    </div>
  )
}

type ExpandedState = VersionDetail | 'loading' | 'error'

/** SC-10: 버전 목록 + 개정. 과거 버전은 읽기 전용, 개정은 READY일 때만. */
export default function RecipeVersions() {
  const { id } = useParams()
  const recipeId = Number(id)
  const navigate = useNavigate()

  const [detail, setDetail] = useState<RecipeDetailResponse | null>(null)
  const [versions, setVersions] = useState<VersionSummary[]>([])
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [expanded, setExpanded] = useState<Record<number, ExpandedState>>({})
  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState<string | null>(null)

  const load = useCallback(async () => {
    if (!Number.isFinite(recipeId) || recipeId <= 0) {
      setNotFound(true)
      setLoading(false)
      return
    }
    setLoading(true)
    setLoadError(null)
    setNotFound(false)
    try {
      const [detailRes, versionsRes] = await Promise.all([
        api.get<RecipeDetailResponse>(`/recipes/${recipeId}`),
        api.get<VersionSummary[]>(`/recipes/${recipeId}/versions`),
      ])
      setDetail(detailRes)
      // 최신순 보장.
      setVersions([...versionsRes].sort((a, b) => b.versionNo - a.versionNo))
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        setNotFound(true)
      } else {
        setLoadError(e instanceof ApiError ? e.message : '버전 목록을 불러오지 못했습니다.')
      }
    } finally {
      setLoading(false)
    }
  }, [recipeId])

  useEffect(() => {
    void load()
  }, [load])

  async function toggleExpand(versionNo: number) {
    const current = expanded[versionNo]
    if (current && typeof current === 'object') {
      // 이미 펼쳐진 버전은 접는다.
      setExpanded((prev) => {
        const next = { ...prev }
        delete next[versionNo]
        return next
      })
      return
    }
    if (current === 'loading') return
    setExpanded((prev) => ({ ...prev, [versionNo]: 'loading' }))
    try {
      const res = await api.get<VersionDetail>(`/recipes/${recipeId}/versions/${versionNo}`)
      setExpanded((prev) => ({ ...prev, [versionNo]: res }))
    } catch {
      setExpanded((prev) => ({ ...prev, [versionNo]: 'error' }))
    }
  }

  const revisionInitial = useMemo(
    () => (detail?.currentVersion ? versionToFormInitial(detail.currentVersion) : undefined),
    [detail],
  )

  async function handleRevisionSubmit(value: RecipeFormValue) {
    if (!detail) return
    setSubmitting(true)
    setSubmitError(null)
    try {
      await api.post(`/recipes/${recipeId}/versions`, {
        lockVersion: detail.lockVersion,
        category: value.category,
        mainIngredientId: value.mainIngredientId,
        mainWeightG: value.mainWeightG,
        servingCount: value.servingCount,
        ingredients: value.ingredients,
        steps: value.steps,
      })
      navigate(`/recipes/${recipeId}`)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'VERSION_CREATE_CONFLICT') {
        // 자동 재시도하지 않는다. 입력은 폼에 그대로 남아 있다.
        setSubmitError('동시 수정이 있었습니다. 다시 시도해 주세요')
      } else if (e instanceof ApiError) {
        setSubmitError(e.message)
      } else {
        setSubmitError('개정에 실패했습니다. 다시 시도해 주세요.')
      }
      setSubmitting(false)
    }
  }

  if (loading) return <LoadingBlock />
  if (notFound) {
    return (
      <div className="page">
        <EmptyState message="찾을 수 없는 레시피입니다." actionLabel="저장함으로" onAction={() => navigate('/library')} />
      </div>
    )
  }
  if (loadError || !detail) {
    return (
      <div className="page">
        <ErrorState message={loadError ?? '버전 목록을 불러오지 못했습니다.'} onRetry={() => void load()} />
      </div>
    )
  }

  const canRevise = detail.status === 'READY' && detail.currentVersion != null

  return (
    <div className="page">
      <h1>버전 목록</h1>

      {versions.length === 0 ? (
        <p className="muted">아직 확정된 버전이 없습니다.</p>
      ) : (
        <div className="card-list">
          {versions.map((v) => {
            const state = expanded[v.versionNo]
            const isOpen = state != null && typeof state === 'object'
            return (
              <div className="card" key={v.versionNo}>
                <div className="row between">
                  <span className="title">v{v.versionNo}</span>
                  <span className="small muted">{fmtDateTime(v.confirmedAt)}</span>
                </div>
                <p className="small muted">
                  {CATEGORY_LABEL[v.category] ?? v.category} · 주재료 중량{' '}
                  {v.mainWeightG != null ? `${fmtQty(v.mainWeightG)}g` : '—'}
                </p>
                <button type="button" className="link-btn" onClick={() => void toggleExpand(v.versionNo)}>
                  {isOpen ? '접기' : '재료·순서 보기'}
                </button>
                {state === 'loading' && <p className="muted small">불러오는 중…</p>}
                {state === 'error' && <p className="field-error">버전 내용을 불러오지 못했습니다.</p>}
                {isOpen && <VersionDetailView version={state} />}
              </div>
            )
          })}
        </div>
      )}

      {canRevise && (
        <>
          <hr className="divider" />
          <h2>기준 개정</h2>
          <p className="hint">최신 버전을 복사해 편집합니다. 저장하면 새 버전이 되고, 과거 버전은 그대로 남습니다.</p>
          <FormError message={submitError} />
          <RecipeForm
            initial={revisionInitial}
            submitLabel="새 버전으로 저장"
            submitting={submitting}
            onSubmit={(value) => void handleRevisionSubmit(value)}
          />
        </>
      )}
    </div>
  )
}
