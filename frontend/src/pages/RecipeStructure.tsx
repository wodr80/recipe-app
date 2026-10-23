import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { RecipeDetailResponse, RecipeResponse } from '../lib/types'
import RecipeForm, { versionToFormInitial, type RecipeFormValue } from '../components/RecipeForm'
import { EmptyState, ErrorState, FormError, LoadingBlock } from '../components/States'

/**
 * SC-09: 구조화.
 * - URL_ONLY면 먼저 POST start-structuring으로 DRAFT 전이한 뒤 폼을 연다 (이미 DRAFT면 호출하지 않음).
 * - 출처 URL은 본문과 섞지 않고 상단에 분리 표시한다.
 * - 원문 붙여넣기 칸은 참고용이다 (MVP 자동 분리 없음). 실제 저장은 아래 폼 → PUT /recipes/{id}/draft.
 */
export default function RecipeStructure() {
  const { id } = useParams()
  const recipeId = Number(id)
  const navigate = useNavigate()

  const [detail, setDetail] = useState<RecipeDetailResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [title, setTitle] = useState('')
  const [pasteText, setPasteText] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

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
      let res = await api.get<RecipeDetailResponse>(`/recipes/${recipeId}`)
      if (res.status === 'URL_ONLY') {
        await api.post<RecipeResponse>(`/recipes/${recipeId}/start-structuring`)
        res = await api.get<RecipeDetailResponse>(`/recipes/${recipeId}`)
      }
      setDetail(res)
      setTitle(res.title)
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        setNotFound(true)
      } else {
        setLoadError(e instanceof ApiError ? e.message : '레시피를 불러오지 못했습니다.')
      }
    } finally {
      setLoading(false)
    }
  }, [recipeId])

  useEffect(() => {
    void load()
  }, [load])

  const initial = useMemo(
    () => (detail?.draftVersion ? versionToFormInitial(detail.draftVersion) : undefined),
    [detail],
  )

  async function handleSubmit(value: RecipeFormValue) {
    if (!detail) return
    setSubmitting(true)
    setError(null)
    try {
      let lockVersion = detail.lockVersion
      // 제목이 바뀌었으면 PATCH를 함께 보낸다. PATCH 응답의 lockVersion을 이어서 쓰면
      // 서버가 버전을 올린 경우에도 PUT이 낡은 값으로 충돌하지 않는다.
      if (title.trim() && title.trim() !== detail.title) {
        const patched = await api.patch<RecipeResponse>(`/recipes/${recipeId}`, {
          title: title.trim(),
          lockVersion,
        })
        lockVersion = patched.lockVersion
      }
      await api.put<RecipeDetailResponse>(`/recipes/${recipeId}/draft`, {
        lockVersion,
        category: value.category,
        mainIngredientId: value.mainIngredientId,
        mainWeightG: value.mainWeightG,
        servingCount: value.servingCount,
        ingredients: value.ingredients,
        steps: value.steps,
      })
      navigate(`/recipes/${recipeId}`)
    } catch (e) {
      if (e instanceof ApiError) {
        setError(
          e.code === 'VERSION_CONFLICT'
            ? '다른 곳에서 먼저 수정됐습니다. 페이지를 새로고침한 뒤 다시 시도해 주세요.'
            : e.message,
        )
      } else {
        setError('저장에 실패했습니다. 다시 시도해 주세요.')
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
        <ErrorState message={loadError ?? '레시피를 불러오지 못했습니다.'} onRetry={() => void load()} />
      </div>
    )
  }

  return (
    <div className="page">
      <h1>레시피 구조화</h1>

      {detail.sourceUrl && (
        <div className="card">
          <span className="small muted">출처</span>
          <p>
            <a href={detail.sourceUrl} target="_blank" rel="noreferrer">
              {detail.sourceUrl}
            </a>
          </p>
        </div>
      )}

      <div className="field">
        <label htmlFor="structure-paste">원문 붙여넣기</label>
        <textarea
          id="structure-paste"
          value={pasteText}
          onChange={(e) => setPasteText(e.target.value)}
          placeholder="블로그·SNS 원문을 붙여넣어 주세요"
        />
        <p className="hint">원문을 보면서 아래 폼을 채워 주세요. 붙여넣은 원문은 자동으로 분리되지 않습니다.</p>
      </div>

      <div className="field">
        <label htmlFor="structure-title">제목</label>
        <input
          id="structure-title"
          type="text"
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="레시피 제목"
        />
      </div>

      <FormError message={error} />

      <RecipeForm
        key={detail.id}
        initial={initial}
        submitLabel="초안 저장"
        submitting={submitting}
        onSubmit={(value) => void handleSubmit(value)}
      />
    </div>
  )
}
