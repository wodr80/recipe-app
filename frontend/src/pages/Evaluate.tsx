import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { AnalysisResponse, EvaluationResponse, LogResponse } from '../lib/types'
import { TASTE_LABEL, VERDICTS, VERDICT_LABEL } from '../lib/labels'
import { EmptyState, ErrorState, FormError, LoadingBlock } from '../components/States'

// SC-14 조리 평가.
// - 평가 대상 맛은 분석 응답(analysis.tastes)에 있는 맛만이다. 차단이어도
//   tastes가 비어 있지 않으면 그 맛들을 평가 대상으로 삼는다.
// - 칩 선택은 로컬 상태로만 유지하고, 저장은 [저장] 버튼에서 칩마다 순차 PATCH 한다.

export default function Evaluate() {
  const params = useParams()
  const navigate = useNavigate()
  const logId = Number(params.logId)

  const [analysis, setAnalysis] = useState<AnalysisResponse | null>(null)
  const [log, setLog] = useState<LogResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)

  const [selections, setSelections] = useState<Record<string, string>>({})
  const [note, setNote] = useState('')
  const [saving, setSaving] = useState(false)
  const [saveError, setSaveError] = useState<string | null>(null)

  const load = async () => {
    setLoading(true)
    setLoadError(null)
    try {
      const [analysisData, logData] = await Promise.all([
        api.get<AnalysisResponse>(`/cooking-logs/${logId}/analysis`),
        api.get<LogResponse>(`/cooking-logs/${logId}`),
      ])
      setAnalysis(analysisData)
      setLog(logData)
    } catch (e) {
      setLoadError(e instanceof ApiError ? e.message : '평가 정보를 불러오지 못했습니다.')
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

  const toggle = (taste: string, verdict: string) => {
    setSelections((prev) => {
      if (prev[taste] === verdict) {
        const next = { ...prev }
        delete next[taste]
        return next
      }
      return { ...prev, [taste]: verdict }
    })
  }

  const save = async () => {
    if (saving) return
    const trimmedNote = note.trim()
    // 맛 순서는 분석 응답 순서를 따른다.
    const ordered = (analysis?.tastes ?? []).filter((t) => selections[t.taste])
    setSaving(true)
    setSaveError(null)
    try {
      if (ordered.length > 0) {
        for (const t of ordered) {
          await api.patch<EvaluationResponse>(`/cooking-logs/${logId}/evaluation`, {
            taste: t.taste,
            verdict: selections[t.taste],
            ...(trimmedNote ? { overallNote: trimmedNote } : {}),
          })
        }
      } else if (trimmedNote) {
        if (!log) {
          setSaveError('기록 정보를 불러오지 못해 소감을 저장할 수 없습니다.')
          return
        }
        await api.patch<LogResponse>(`/cooking-logs/${logId}`, {
          lockVersion: log.lockVersion,
          memo: trimmedNote,
        })
      }
      navigate(`/logs/${logId}`)
    } catch (e) {
      setSaveError(e instanceof ApiError ? e.message : '평가 저장에 실패했습니다.')
    } finally {
      setSaving(false)
    }
  }

  const skip = () => {
    // 아무것도 보내지 않는다.
    navigate(`/logs/${logId}`)
  }

  if (loading) return <LoadingBlock />
  if (loadError) return <ErrorState message={loadError} onRetry={() => void load()} />
  if (!analysis) return <EmptyState message="평가할 분석 결과가 없습니다." />

  const tastes = analysis.tastes ?? []

  return (
    <div className="page">
      <h1>조리 평가</h1>

      {tastes.length === 0 ? (
        <EmptyState message="평가할 맛 항목이 없습니다." />
      ) : (
        tastes.map((t) => (
          <div key={t.taste} className="card" style={{ marginBottom: 8 }}>
            <div className="row between">
              <strong>{TASTE_LABEL[t.taste] ?? t.taste}</strong>
              <div className="chips">
                {VERDICTS.map((v) => (
                  <button
                    key={v}
                    type="button"
                    className={selections[t.taste] === v ? 'chip selected' : 'chip'}
                    onClick={() => toggle(t.taste, v)}
                  >
                    {VERDICT_LABEL[v] ?? v}
                  </button>
                ))}
              </div>
            </div>
          </div>
        ))
      )}

      <div className="field" style={{ marginTop: 12 }}>
        <label htmlFor="eval-note">한 줄 소감 (선택)</label>
        <input
          id="eval-note"
          type="text"
          value={note}
          onChange={(e) => setNote(e.target.value)}
          placeholder="예: 다음에는 설탕을 조금 줄이기"
        />
      </div>

      <FormError message={saveError} />

      <div className="row" style={{ marginTop: 12 }}>
        <button type="button" className="btn primary" disabled={saving} onClick={() => void save()}>
          {saving ? '저장 중…' : '저장'}
        </button>
        <button type="button" className="btn" disabled={saving} onClick={skip}>
          건너뛰고 저장
        </button>
      </div>
    </div>
  )
}
