import { TASTE_LABEL } from '../lib/labels'
import type { AnalysisResponse, AnalysisTaste } from '../lib/types'
import { BlockNotice } from './States'

// 분석 결과 공용 렌더링 (SC-13 분석 화면, SC-15 스냅샷 상세에서 재사용).
// 표시 규칙: AnalysisResponse의 점수·증감률·display는 서버가 표시값으로
// 반올림을 마친 완성값이므로, 여기서 다시 반올림하거나 증감률을 재계산하지 않는다.
// 처방형 추천이나 절대 평가 문구는 만들지 않는다.

function tasteLabel(taste: string): string {
  return TASTE_LABEL[taste] ?? taste
}

/** 'SWEET:SALTY' 같은 코드 쌍 → '단맛:짠맛'. */
function pairLabel(pair: string): string {
  return pair
    .split(':')
    .map((code) => tasteLabel(code.trim()))
    .join(':')
}

/**
 * 맛 1종의 수치 표기.
 * - 서버 display가 있으면 그대로 쓴다. display가 증감률('%')만 담고 있으면
 *   점수 쌍을 앞에 붙여 보여주되, 퍼센트 자체는 재계산하지 않고 display를 그대로 쓴다.
 * - display가 없을 때만 '{맛} {기준} → {실제}' + changeRatePercent를 조합한다.
 */
function tasteValueText(t: AnalysisTaste): string {
  const label = tasteLabel(t.taste)
  const base = t.baseScore === null || t.baseScore === undefined ? '—' : String(t.baseScore)
  const actual = t.actualScore === null || t.actualScore === undefined ? '—' : String(t.actualScore)

  if (t.display) {
    // ADDED/VANISHED 등 문장형 표기는 서버 문구를 그대로 우선한다.
    if (t.notation && t.notation !== 'RATE') return t.display
    if (/^[+-]?\d+(\.\d+)?%$/.test(t.display.trim())) {
      return `${base} → ${actual} (${t.display})`
    }
    return t.display
  }

  let text = `${label} ${base} → ${actual}`
  if (t.changeRatePercent !== null && t.changeRatePercent !== undefined) {
    const rate = t.changeRatePercent
    text += ` (${rate > 0 ? '+' : ''}${rate}%)`
  }
  return text
}

export function TasteBars({ tastes }: { tastes: AnalysisTaste[] }) {
  if (tastes.length === 0) {
    return <p className="muted">표시할 맛 분석이 없습니다.</p>
  }

  // 막대 길이는 응답 내 최대 점수 기준 비율로만 정한다 (시각 길이용, 수치 재계산 아님).
  const max = tastes.reduce((acc, t) => {
    const b = t.baseScore ?? 0
    const a = t.actualScore ?? 0
    return Math.max(acc, b, a)
  }, 0)
  const widthPct = (value: number | null) => {
    if (value === null || max <= 0) return 0
    return Math.max(0, Math.min(100, (value / max) * 100))
  }

  return (
    <div className="taste-bars">
      {tastes.map((t) => (
        <div className="taste-row" key={t.taste}>
          <div className="taste-head">
            <span>{tasteLabel(t.taste)}</span>
            <span>{tasteValueText(t)}</span>
          </div>
          <div className="row">
            <span className="bar-label">기준</span>
            <div className="bar-track" style={{ flex: 1 }}>
              <div className="bar-fill base" style={{ width: `${widthPct(t.baseScore)}%` }} />
            </div>
          </div>
          <div className="row">
            <span className="bar-label">실제</span>
            <div className="bar-track" style={{ flex: 1 }}>
              <div className="bar-fill actual" style={{ width: `${widthPct(t.actualScore)}%` }} />
            </div>
          </div>
        </div>
      ))}
    </div>
  )
}

export default function AnalysisView({ analysis }: { analysis: AnalysisResponse }) {
  const ratios = analysis.tasteRatios ?? []
  const changed = analysis.changedIngredients ?? []
  const excluded = analysis.excludedIngredients ?? []

  return (
    <div>
      {!analysis.normalized ? (
        <BlockNotice blockReason={analysis.blockReason} />
      ) : (
        <TasteBars tastes={analysis.tastes ?? []} />
      )}

      {ratios.length > 0 && (
        <section>
          <h3>맛 비율</h3>
          <div className="card-list">
            {ratios.map((r) => (
              <div className="card" key={r.pair}>
                {pairLabel(r.pair)}{' '}
                {r.base === null || r.base === undefined ? '—' : String(r.base)} →{' '}
                {r.actual === null || r.actual === undefined ? '—' : String(r.actual)}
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
