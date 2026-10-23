import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { MeResponse, SummaryResponse } from '../lib/types'
import { STATUS_LABEL } from '../lib/labels'
import { fmtDate } from '../lib/format'
import { ErrorState, LoadingBlock } from '../components/States'

// SC-16 마이: 내 정보 + 요약(레시피 수·기록 수·상태별 건수) + 메뉴.
// 내보내기는 준비 중으로 비활성 표시만 하고 API를 호출하지 않는다.
export default function My() {
  const navigate = useNavigate()

  const [me, setMe] = useState<MeResponse | null>(null)
  const [meError, setMeError] = useState<string | null>(null)
  const [summary, setSummary] = useState<SummaryResponse | null>(null)
  const [summaryError, setSummaryError] = useState<string | null>(null)
  const [reloadKey, setReloadKey] = useState(0)

  const load = useCallback(async () => {
    setMeError(null)
    setSummaryError(null)
    const [meResult, summaryResult] = await Promise.allSettled([
      api.get<MeResponse>('/me'),
      api.get<SummaryResponse>('/me/summary'),
    ])
    if (meResult.status === 'fulfilled') {
      setMe(meResult.value)
    } else {
      setMe(null)
      setMeError(
        meResult.reason instanceof ApiError
          ? meResult.reason.message
          : '내 정보를 불러오지 못했습니다.',
      )
    }
    if (summaryResult.status === 'fulfilled') {
      setSummary(summaryResult.value)
    } else {
      setSummary(null)
      setSummaryError(
        summaryResult.reason instanceof ApiError
          ? summaryResult.reason.message
          : '요약 정보를 불러오지 못했습니다.',
      )
    }
  }, [])

  useEffect(() => {
    void load()
  }, [load, reloadKey])

  const statusEntries = summary ? Object.entries(summary.recipeCountByStatus) : []

  return (
    <div className="page">
      <h1>마이</h1>

      {meError ? (
        <ErrorState message={meError} onRetry={() => setReloadKey((v) => v + 1)} />
      ) : me === null ? (
        <LoadingBlock />
      ) : (
        <div className="card">
          <p className="title">{me.displayName}</p>
          <div className="kv">
            <span className="muted">이메일</span>
            <span>{me.email}</span>
          </div>
          <div className="kv">
            <span className="muted">가입일</span>
            <span>{fmtDate(me.createdAt)}</span>
          </div>
        </div>
      )}

      <h2>내 활동 요약</h2>
      {summaryError ? (
        <ErrorState message={summaryError} onRetry={() => setReloadKey((v) => v + 1)} />
      ) : summary === null ? (
        // 프로필 영역에서 이미 로딩 표시 중이면 중복 표시하지 않는다.
        me ? <LoadingBlock /> : null
      ) : (
        <div className="card">
          <div className="kv">
            <span className="muted">저장한 레시피</span>
            <span>{summary.recipeCount}개</span>
          </div>
          <div className="kv">
            <span className="muted">조리 기록</span>
            <span>{summary.cookingLogCount}개</span>
          </div>
          {statusEntries.map(([status, count]) => (
            <div className="kv" key={status}>
              <span className="muted">{STATUS_LABEL[status] ?? status}</span>
              <span>{count}개</span>
            </div>
          ))}
        </div>
      )}

      <h2>메뉴</h2>
      <div className="card-list">
        <div
          className="card clickable"
          role="button"
          tabIndex={0}
          onClick={() => navigate('/my/logs')}
          onKeyDown={(e) => {
            if (e.key === 'Enter') navigate('/my/logs')
          }}
        >
          <span className="title">내 기록 목록</span>
        </div>
        <div
          className="card clickable"
          role="button"
          tabIndex={0}
          onClick={() => navigate('/my/settings')}
          onKeyDown={(e) => {
            if (e.key === 'Enter') navigate('/my/settings')
          }}
        >
          <span className="title">계정 설정</span>
        </div>
        <div className="card" aria-disabled="true" style={{ opacity: 0.55 }}>
          <div className="row between">
            <span className="title">내보내기</span>
            <span className="badge gray">준비 중</span>
          </div>
          <p className="small muted">데이터 내보내기는 준비 중입니다.</p>
        </div>
      </div>
    </div>
  )
}
