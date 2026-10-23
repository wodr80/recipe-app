import { useEffect, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { RecipeDetailResponse, StepDetail } from '../lib/types'
import { clearCookMode, loadCookMode, saveCookMode } from '../lib/local'
import { EmptyState, ErrorState, LoadingBlock } from '../components/States'

// SC-12 요리 모드.
// - 기준 버전(currentVersion ?? draftVersion)의 steps를 단계별로 크게 보여준다.
// - 진입·단계 이동마다 세션을 저장해 셸의 복귀 배너가 이어갈 수 있게 한다.
// - Wake Lock은 시도만 하고, 실패·미지원이어도 안내 없이 조용히 넘어간다.

interface WakeLockSentinelLike {
  release: () => Promise<void>
}

export default function CookMode() {
  const params = useParams()
  const navigate = useNavigate()
  const recipeId = Number(params.id)

  const [recipe, setRecipe] = useState<RecipeDetailResponse | null>(null)
  const [steps, setSteps] = useState<StepDetail[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [stepIndex, setStepIndex] = useState(0)

  const startedAtRef = useRef<number>(Date.now())
  const sessionReadyRef = useRef(false)
  const wakeLockRef = useRef<WakeLockSentinelLike | null>(null)

  // Wake Lock: 진입 시 시도, 화면을 나갈 때 해제. 실패는 조용히 무시한다.
  useEffect(() => {
    let cancelled = false
    const nav = navigator as unknown as {
      wakeLock?: { request: (type: string) => Promise<WakeLockSentinelLike> }
    }
    if (nav.wakeLock) {
      nav.wakeLock
        .request('screen')
        .then((sentinel) => {
          if (cancelled) {
            void sentinel.release().catch(() => undefined)
          } else {
            wakeLockRef.current = sentinel
          }
        })
        .catch(() => undefined)
    }
    return () => {
      cancelled = true
      const sentinel = wakeLockRef.current
      wakeLockRef.current = null
      if (sentinel) void sentinel.release().catch(() => undefined)
    }
  }, [])

  useEffect(() => {
    if (!Number.isFinite(recipeId)) {
      setLoading(false)
      setLoadError('레시피 주소가 올바르지 않습니다.')
      return
    }
    let cancelled = false
    ;(async () => {
      setLoading(true)
      setLoadError(null)
      try {
        const data = await api.get<RecipeDetailResponse>(`/recipes/${recipeId}`)
        if (cancelled) return
        setRecipe(data)
        const version = data.currentVersion ?? data.draftVersion
        const list = [...(version?.steps ?? [])].sort((a, b) => a.stepNo - b.stepNo)
        setSteps(list)

        const existing = loadCookMode()
        const sameRecipe = existing !== null && existing.recipeId === recipeId
        const initialIndex =
          sameRecipe && list.length > 0
            ? Math.min(Math.max(existing.stepIndex, 0), list.length - 1)
            : 0
        startedAtRef.current = sameRecipe ? existing.startedAt : Date.now()
        setStepIndex(initialIndex)
        sessionReadyRef.current = true
        // 진입 시 세션 저장
        saveCookMode({
          recipeId,
          recipeTitle: data.title,
          stepIndex: initialIndex,
          startedAt: startedAtRef.current,
        })
      } catch (e) {
        if (cancelled) return
        setLoadError(e instanceof ApiError ? e.message : '레시피를 불러오지 못했습니다.')
      } finally {
        if (!cancelled) setLoading(false)
      }
    })()
    return () => {
      cancelled = true
    }
  }, [recipeId])

  const goTo = (next: number) => {
    if (!recipe) return
    const clamped = Math.min(Math.max(next, 0), Math.max(steps.length - 1, 0))
    setStepIndex(clamped)
    if (sessionReadyRef.current) {
      saveCookMode({
        recipeId,
        recipeTitle: recipe.title,
        stepIndex: clamped,
        startedAt: startedAtRef.current,
      })
    }
  }

  const finish = () => {
    clearCookMode()
    navigate(`/recipes/${recipeId}/cook`)
  }

  if (loading) return <LoadingBlock />
  if (loadError) return <ErrorState message={loadError} />
  if (!recipe) return <EmptyState message="레시피를 찾을 수 없습니다." />

  if (steps.length === 0) {
    return (
      <div className="page">
        <h1>{recipe.title}</h1>
        <EmptyState message="등록된 조리 순서가 없습니다." actionLabel="조리 끝내기" onAction={finish} />
      </div>
    )
  }

  const current = steps[stepIndex]
  const isLast = stepIndex >= steps.length - 1

  return (
    <div className="page">
      <h1>{recipe.title}</h1>
      <div className="cook-mode-step">
        <div className="step-count">
          {stepIndex + 1} / {steps.length}
        </div>
        <div className="step-content">{current.content}</div>
      </div>
      <div className="cook-mode-nav">
        <button type="button" className="btn" disabled={stepIndex === 0} onClick={() => goTo(stepIndex - 1)}>
          이전
        </button>
        {isLast ? (
          <button type="button" className="btn primary" onClick={finish}>
            조리 끝내기
          </button>
        ) : (
          <button type="button" className="btn" onClick={() => goTo(stepIndex + 1)}>
            다음
          </button>
        )}
      </div>
      {!isLast && (
        <button type="button" className="btn block" style={{ marginTop: 8 }} onClick={finish}>
          조리 끝내기
        </button>
      )}
    </div>
  )
}
