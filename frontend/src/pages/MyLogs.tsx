import { useCallback, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { LogResponse, PageResponse, RecipeResponse } from '../lib/types'
import { TASTE_LABEL } from '../lib/labels'
import { fmtDateTime, fmtRatePercent, fmtScore1 } from '../lib/format'
import { EmptyState, ErrorState, LoadingBlock } from '../components/States'

// SC-17 내 기록 목록: [더 보기] 누적 페이지네이션.
//
// [근사 구현] LogResponse에는 레시피 제목이 없어서, recipeId별로 레시피를 조회해
// 제목을 채운다. 조회한 제목은 이 화면 안에서만 캐시한다(페이지 단위 로드 시 누락분만 조회).

const PAGE_SIZE = 20

function errorMessage(err: unknown): string {
  return err instanceof ApiError ? err.message : '조리 기록을 불러오지 못했습니다.'
}

/** 대표 맛 변화 한 줄: 정규화된 스냅샷에서 |변화율|이 가장 큰 맛 하나만 고른다. */
function tasteSummary(log: LogResponse): string {
  const snapshot = log.latestSnapshot
  if (!snapshot) return '아직 분석 정보가 없습니다'
  if (!snapshot.normalized) return '점수 비교 없이 비율만 분석됨'

  let best: { label: string; base: number; actual: number; rate: string; absRate: number } | null =
    null
  for (const taste of snapshot.tastes) {
    if (taste.baseScore == null || taste.actualScore == null) continue
    const rate = fmtRatePercent(taste.baseScore, taste.actualScore)
    if (rate === null) continue
    const absRate = Math.abs((taste.actualScore - taste.baseScore) / taste.baseScore)
    if (!best || absRate > best.absRate) {
      best = {
        label: TASTE_LABEL[taste.taste] ?? taste.taste,
        base: taste.baseScore,
        actual: taste.actualScore,
        rate,
        absRate,
      }
    }
  }
  if (!best) return '뚜렷한 맛 변화가 없습니다'
  return `${best.label} ${fmtScore1(best.base)} → ${fmtScore1(best.actual)} (${best.rate})`
}

export default function MyLogs() {
  const navigate = useNavigate()

  const [items, setItems] = useState<LogResponse[]>([])
  const [page, setPage] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [titles, setTitles] = useState<Record<number, string>>({})
  const titlesRef = useRef<Record<number, string>>({})

  const fillTitles = useCallback(async (logs: LogResponse[]) => {
    const missing = [...new Set(logs.map((log) => log.recipeId))].filter(
      (id) => !(id in titlesRef.current),
    )
    if (missing.length === 0) return
    const results = await Promise.allSettled(
      missing.map((id) => api.get<RecipeResponse>(`/recipes/${id}`)),
    )
    const next = { ...titlesRef.current }
    results.forEach((result, index) => {
      const id = missing[index]
      next[id] = result.status === 'fulfilled' ? result.value.title : '제목을 불러올 수 없습니다'
    })
    titlesRef.current = next
    setTitles(next)
  }, [])

  const loadFirst = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await api.get<PageResponse<LogResponse>>(
        `/cooking-logs?page=0&size=${PAGE_SIZE}`,
      )
      setItems(res.content)
      setPage(res.page)
      setTotalElements(res.totalElements)
      void fillTitles(res.content)
    } catch (err) {
      setItems([])
      setTotalElements(0)
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [fillTitles])

  useEffect(() => {
    void loadFirst()
  }, [loadFirst])

  const handleLoadMore = async () => {
    if (loadingMore || loading) return
    setLoadingMore(true)
    setError(null)
    try {
      const res = await api.get<PageResponse<LogResponse>>(
        `/cooking-logs?page=${page + 1}&size=${PAGE_SIZE}`,
      )
      setItems((prev) => [...prev, ...res.content])
      setPage(res.page)
      setTotalElements(res.totalElements)
      void fillTitles(res.content)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoadingMore(false)
    }
  }

  const hasMore = items.length < totalElements

  return (
    <div className="page">
      <h1>내 기록 목록</h1>

      {loading ? (
        <LoadingBlock />
      ) : error && items.length === 0 ? (
        <ErrorState message={error} onRetry={() => void loadFirst()} />
      ) : items.length === 0 ? (
        <EmptyState message="아직 조리 기록이 없습니다" />
      ) : (
        <>
          <div className="card-list">
            {items.map((log) => (
              <div
                key={log.id}
                className="card clickable"
                role="button"
                tabIndex={0}
                onClick={() => navigate(`/logs/${log.id}`)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') navigate(`/logs/${log.id}`)
                }}
              >
                <div className="row between">
                  <span className="title">{titles[log.recipeId] ?? '레시피'}</span>
                  {log.recipeVersionNo != null && (
                    <span className="badge gray">기준 v{log.recipeVersionNo}</span>
                  )}
                </div>
                <p className="small muted">{fmtDateTime(log.cookedAt)}</p>
                <p className="small">{tasteSummary(log)}</p>
              </div>
            ))}
          </div>
          {error && <ErrorState message={error} onRetry={() => void handleLoadMore()} />}
          {hasMore && (
            <button
              type="button"
              className="btn block"
              onClick={() => void handleLoadMore()}
              disabled={loadingMore}
            >
              {loadingMore ? '불러오는 중…' : '더 보기'}
            </button>
          )}
        </>
      )}
    </div>
  )
}
