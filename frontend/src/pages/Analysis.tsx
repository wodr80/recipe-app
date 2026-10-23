import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { AnalysisResponse, FeedbackResponse, LogResponse } from '../lib/types'
import { ErrorState, FormError, LoadingBlock } from '../components/States'
import AnalysisView from '../components/AnalysisView'

// SC-13 분석 결과.
// - TasteAnalysis 응답은 서버 완성값이므로 AnalysisView가 그대로 표시한다.
// - 차단 상태에서는 중량을 입력해 PATCH로 재분석을 유도할 수 있다.

export default function Analysis() {
  const params = useParams()
  const navigate = useNavigate()
  const logId = Number(params.logId)

  const [log, setLog] = useState<LogResponse | null>(null)
  const [analysis, setAnalysis] = useState<AnalysisResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)

  const [weight, setWeight] = useState('')
  const [patchingWeight, setPatchingWeight] = useState(false)
  const [reanalyzing, setReanalyzing] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)

  const [helpful, setHelpful] = useState<boolean | null>(null)
  const [feedbackSaving, setFeedbackSaving] = useState(false)

  const load = async () => {
    setLoading(true)
    setLoadError(null)
    try {
      const [logData, analysisData] = await Promise.all([
        api.get<LogResponse>(`/cooking-logs/${logId}`),
        api.get<AnalysisResponse>(`/cooking-logs/${logId}/analysis`),
      ])
      setLog(logData)
      setAnalysis(analysisData)
      setWeight(
        logData.mainWeightGActual !== null && logData.mainWeightGActual !== undefined
          ? String(logData.mainWeightGActual)
          : '',
      )
    } catch (e) {
      setLoadError(e instanceof ApiError ? e.message : '분석 결과를 불러오지 못했습니다.')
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

  const submitWeight = async () => {
    if (!log || patchingWeight) return
    const value = weight.trim() === '' ? null : Number(weight)
    if (value === null || Number.isNaN(value)) {
      setActionError('주재료 중량을 입력해 주세요.')
      return
    }
    setPatchingWeight(true)
    setActionError(null)
    try {
      const updated = await api.patch<LogResponse>(`/cooking-logs/${logId}`, {
        lockVersion: log.lockVersion,
        mainWeightGActual: value,
      })
      setLog(updated)
      const refreshed = await api.get<AnalysisResponse>(`/cooking-logs/${logId}/analysis`)
      setAnalysis(refreshed)
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '중량 저장에 실패했습니다.')
    } finally {
      setPatchingWeight(false)
    }
  }

  const reanalyze = async () => {
    if (reanalyzing) return
    setReanalyzing(true)
    setActionError(null)
    try {
      const refreshed = await api.post<AnalysisResponse>(`/cooking-logs/${logId}/reanalyze`)
      setAnalysis(refreshed)
      // lockVersion 등 기록 측 최신 상태를 함께 맞춘다.
      try {
        const logData = await api.get<LogResponse>(`/cooking-logs/${logId}`)
        setLog(logData)
      } catch {
        // 분석 응답 갱신은 끝났으므로 기록 재조회 실패는 무시한다.
      }
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '재분석에 실패했습니다.')
    } finally {
      setReanalyzing(false)
    }
  }

  const sendFeedback = async (value: boolean) => {
    if (feedbackSaving) return
    setFeedbackSaving(true)
    setActionError(null)
    try {
      const res = await api.patch<FeedbackResponse>(`/cooking-logs/${logId}/analysis/feedback`, {
        helpful: value,
      })
      setHelpful(res.helpful)
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '피드백 저장에 실패했습니다.')
    } finally {
      setFeedbackSaving(false)
    }
  }

  if (loading) return <LoadingBlock />
  if (loadError) return <ErrorState message={loadError} onRetry={() => void load()} />
  if (!analysis) return <ErrorState message="분석 결과가 없습니다." onRetry={() => void load()} />

  return (
    <div className="page">
      <h1>맛 분석</h1>

      <AnalysisView analysis={analysis} />

      {!analysis.normalized && log && (
        <section className="card" style={{ marginTop: 16 }}>
          <h3 style={{ marginTop: 0 }}>중량 입력하고 다시 분석</h3>
          <div className="field">
            <label htmlFor="analysis-weight">주재료 실제 중량 (g)</label>
            <input
              id="analysis-weight"
              type="number"
              min="0"
              step="any"
              value={weight}
              onChange={(e) => setWeight(e.target.value)}
            />
          </div>
          <button
            type="button"
            className="btn primary block"
            disabled={patchingWeight || weight.trim() === ''}
            onClick={() => void submitWeight()}
          >
            {patchingWeight ? '분석 중…' : '중량 입력하고 다시 분석'}
          </button>
        </section>
      )}

      <FormError message={actionError} />

      <section style={{ marginTop: 16 }}>
        <p className="small muted">재분석하면 이전 결과도 이력에 남습니다.</p>
        <button type="button" className="btn block" disabled={reanalyzing} onClick={() => void reanalyze()}>
          {reanalyzing ? '재분석 중…' : '재분석'}
        </button>
      </section>

      <section className="card" style={{ marginTop: 16 }}>
        <p style={{ marginTop: 0 }}>이 분석이 도움이 됐나요?</p>
        <div className="row">
          <button
            type="button"
            className={helpful === true ? 'btn primary' : 'btn'}
            disabled={feedbackSaving}
            onClick={() => void sendFeedback(true)}
          >
            도움됨
          </button>
          <button
            type="button"
            className={helpful === false ? 'btn primary' : 'btn'}
            disabled={feedbackSaving}
            onClick={() => void sendFeedback(false)}
          >
            아니요
          </button>
          {helpful !== null && (
            <span className="small muted">{helpful ? '도움됨으로 저장됨' : '아니요로 저장됨'}</span>
          )}
        </div>
      </section>

      <div className="row" style={{ marginTop: 16 }}>
        <button type="button" className="btn primary" onClick={() => navigate(`/logs/${logId}/evaluate`)}>
          평가하고 저장하기
        </button>
        <button type="button" className="btn" onClick={() => navigate(`/logs/${logId}`)}>
          기록 상세로
        </button>
      </div>
    </div>
  )
}
