import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type {
  AnalysisResponse,
  LogResponse,
  SnapshotSummary,
  SnapshotSummaryItem,
} from '../lib/types'
import { TASTE_LABEL, UNIT_LABEL } from '../lib/labels'
import { fmtDateTime, fmtQty, fmtRatePercent, fmtScore1 } from '../lib/format'
import { BlockNotice, EmptyState, ErrorState, FormError, LoadingBlock } from '../components/States'
import AnalysisView from '../components/AnalysisView'

// SC-15 조리 기록 상세.
// - 최신 스냅샷 요약(SnapshotSummary)은 원 정밀도 값이므로 fmtScore1/fmtRatePercent로
//   클라이언트에서 포맷한다. 스냅샷 상세(AnalysisResponse)는 서버 완성값을 그대로 쓴다.

function pairLabel(pair: string): string {
  return pair
    .split(':')
    .map((code) => TASTE_LABEL[code.trim()] ?? code.trim())
    .join(':')
}

function SummaryView({ summary }: { summary: SnapshotSummary }) {
  const tastes = summary.tastes ?? []
  const ratios = summary.tasteRatios ?? []
  const changed = summary.changedIngredients ?? []
  const excluded = summary.excludedIngredients ?? []

  return (
    <div>
      {!summary.normalized ? (
        <BlockNotice blockReason={summary.blockReason} />
      ) : (
        <div className="card-list">
          {tastes.map((t) => {
            const label = TASTE_LABEL[t.taste] ?? t.taste
            const isAdded =
              t.baseScore !== null && t.baseScore === 0 && t.actualScore !== null && t.actualScore !== 0
            const rate = fmtRatePercent(t.baseScore, t.actualScore)
            return (
              <div className="card" key={t.taste}>
                {isAdded ? (
                  <span>
                    기준에 없던 {label}이 추가됨 (0 → {fmtScore1(t.actualScore)})
                  </span>
                ) : (
                  <span>
                    {label} {fmtScore1(t.baseScore)} → {fmtScore1(t.actualScore)}
                    {rate ? ` (${rate})` : ''}
                  </span>
                )}
              </div>
            )
          })}
        </div>
      )}

      {ratios.length > 0 && (
        <section>
          <h3>맛 비율</h3>
          <div className="card-list">
            {ratios.map((r) => (
              <div className="card" key={r.pair}>
                {pairLabel(r.pair)} {fmtQty(r.base)} → {fmtQty(r.actual)}
              </div>
            ))}
          </div>
        </section>
      )}

      {changed.length > 0 && (
        <section>
          <h3>변경된 조미료</h3>
          <div className="card-list">
            {changed.map((c, idx) => (
              <div className="card" key={`${c.name}-${idx}`}>
                {c.name} {c.baseQty} → {c.actualQty}
              </div>
            ))}
          </div>
        </section>
      )}

      {excluded.length > 0 && (
        <p className="small muted">환산할 수 없어 제외된 재료: {excluded.join(', ')}</p>
      )}
    </div>
  )
}

export default function LogDetail() {
  const params = useParams()
  const navigate = useNavigate()
  const logId = Number(params.logId)

  const [log, setLog] = useState<LogResponse | null>(null)
  const [snapshots, setSnapshots] = useState<SnapshotSummaryItem[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)

  const [memoDraft, setMemoDraft] = useState('')
  const [memoSaving, setMemoSaving] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)

  const [selectedSnapshotId, setSelectedSnapshotId] = useState<number | null>(null)
  const [snapshotDetail, setSnapshotDetail] = useState<AnalysisResponse | null>(null)
  const [snapshotLoading, setSnapshotLoading] = useState(false)
  const [snapshotError, setSnapshotError] = useState<string | null>(null)

  const [reanalyzing, setReanalyzing] = useState(false)
  const [deleting, setDeleting] = useState(false)

  const load = async () => {
    setLoading(true)
    setLoadError(null)
    try {
      const [logData, snapshotList] = await Promise.all([
        api.get<LogResponse>(`/cooking-logs/${logId}`),
        api.get<SnapshotSummaryItem[]>(`/cooking-logs/${logId}/snapshots`),
      ])
      setLog(logData)
      setMemoDraft(logData.memo ?? '')
      setSnapshots(snapshotList ?? [])
    } catch (e) {
      setLoadError(e instanceof ApiError ? e.message : '조리 기록을 불러오지 못했습니다.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (!Number.isFinite(logId)) {
      setLoading(false)
      setLoadError('기록 주소가 올바르지 않습니다.')
      return
    }
    void load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [logId])

  const saveMemo = async () => {
    if (!log || memoSaving) return
    setMemoSaving(true)
    setActionError(null)
    try {
      const updated = await api.patch<LogResponse>(`/cooking-logs/${logId}`, {
        lockVersion: log.lockVersion,
        memo: memoDraft,
      })
      setLog(updated)
      setMemoDraft(updated.memo ?? '')
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '메모 저장에 실패했습니다.')
    } finally {
      setMemoSaving(false)
    }
  }

  const selectSnapshot = async (snapshotId: number) => {
    setSelectedSnapshotId(snapshotId)
    setSnapshotLoading(true)
    setSnapshotError(null)
    setSnapshotDetail(null)
    try {
      const detail = await api.get<AnalysisResponse>(
        `/cooking-logs/${logId}/snapshots/${snapshotId}`,
      )
      setSnapshotDetail(detail)
    } catch (e) {
      setSnapshotError(e instanceof ApiError ? e.message : '스냅샷 상세를 불러오지 못했습니다.')
    } finally {
      setSnapshotLoading(false)
    }
  }

  const reanalyze = async () => {
    if (reanalyzing) return
    setReanalyzing(true)
    setActionError(null)
    try {
      await api.post<AnalysisResponse>(`/cooking-logs/${logId}/reanalyze`)
      setSelectedSnapshotId(null)
      setSnapshotDetail(null)
      await load()
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '재분석에 실패했습니다.')
    } finally {
      setReanalyzing(false)
    }
  }

  const remove = async () => {
    if (deleting) return
    if (!window.confirm('이 조리 기록을 삭제할까요?')) return
    setDeleting(true)
    setActionError(null)
    try {
      await api.del<void>(`/cooking-logs/${logId}`)
      navigate('/my/logs')
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '삭제에 실패했습니다.')
      setDeleting(false)
    }
  }

  if (loading) return <LoadingBlock />
  if (loadError) return <ErrorState message={loadError} onRetry={() => void load()} />
  if (!log) return <EmptyState message="조리 기록을 찾을 수 없습니다." />

  return (
    <div className="page">
      <div className="page-head">
        <h1>조리 기록 상세</h1>
        <button type="button" className="btn small" onClick={() => navigate(`/logs/${logId}/analysis`)}>
          분석 보기
        </button>
      </div>

      <div className="card">
        <div className="kv">
          <span className="muted">기준 버전</span>
          <span>{log.recipeVersionNo !== null && log.recipeVersionNo !== undefined ? `v${log.recipeVersionNo}` : '—'}</span>
        </div>
        <div className="kv">
          <span className="muted">조리 일시</span>
          <span>{fmtDateTime(log.cookedAt)}</span>
        </div>
        <div className="kv">
          <span className="muted">주재료 실제 중량</span>
          <span>
            {log.mainWeightGActual !== null && log.mainWeightGActual !== undefined
              ? `${fmtQty(log.mainWeightGActual)} g`
              : '—'}
          </span>
        </div>
      </div>

      <h2>실제 재료</h2>
      {(log.ingredients ?? []).length === 0 ? (
        <EmptyState message="등록된 재료가 없습니다." />
      ) : (
        <div className="card-list">
          {[...(log.ingredients ?? [])]
            .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
            .map((ing) => (
              <div className="card" key={ing.id}>
                {ing.ingredientName}{' '}
                <span className="muted">
                  {fmtQty(ing.quantity)}
                  {ing.unit ? ` ${UNIT_LABEL[ing.unit] ?? ing.unit}` : ''}
                </span>
              </div>
            ))}
        </div>
      )}

      <h2>최신 분석 요약</h2>
      {log.latestSnapshot ? (
        <SummaryView summary={log.latestSnapshot} />
      ) : (
        <EmptyState message="아직 분석 요약이 없습니다." />
      )}

      <h2>메모</h2>
      <div className="field">
        <textarea value={memoDraft} onChange={(e) => setMemoDraft(e.target.value)} />
      </div>
      <button type="button" className="btn" disabled={memoSaving} onClick={() => void saveMemo()}>
        {memoSaving ? '저장 중…' : '메모 수정'}
      </button>

      <FormError message={actionError} />

      <h2>스냅샷 이력</h2>
      {snapshots.length === 0 ? (
        <EmptyState message="스냅샷 이력이 없습니다." />
      ) : (
        <div className="card-list">
          {snapshots.map((item) => (
            <div
              key={item.snapshotId}
              className="card clickable"
              onClick={() => void selectSnapshot(item.snapshotId)}
            >
              <div className="row between">
                <span>{fmtDateTime(item.createdAt)}</span>
                {item.latest && <span className="badge">최신</span>}
              </div>
              <div className="small muted">
                {item.normalized ? '점수 비교 가능' : '비율만 표시'}
                {selectedSnapshotId === item.snapshotId ? ' · 선택됨' : ''}
              </div>
            </div>
          ))}
        </div>
      )}

      {selectedSnapshotId !== null && (
        <section style={{ marginTop: 12 }}>
          <h3>스냅샷 상세</h3>
          {snapshotLoading && <LoadingBlock />}
          {snapshotError && <ErrorState message={snapshotError} />}
          {snapshotDetail && <AnalysisView analysis={snapshotDetail} />}
        </section>
      )}

      <hr className="divider" />
      <div className="row wrap">
        <button type="button" className="btn" disabled={reanalyzing} onClick={() => void reanalyze()}>
          {reanalyzing ? '재분석 중…' : '재분석'}
        </button>
        <button type="button" className="btn danger" disabled={deleting} onClick={() => void remove()}>
          {deleting ? '삭제 중…' : '삭제'}
        </button>
      </div>
    </div>
  )
}
