// 표시 포맷 규칙 (결정 1):
// - TasteAnalysis 응답의 표시값은 서버가 이미 반올림했으므로 그대로 쓴다.
// - CookingLog 요약(SnapshotSummary) 등 원 정밀도 값은 여기서 소수 1자리로 포맷한다.

/** 원 정밀도 점수 → 소수 1자리 문자열. */
export function fmtScore1(value: number | null | undefined): string {
  if (value === null || value === undefined) return '—'
  return (Math.round(value * 10) / 10).toFixed(1)
}

/** 수량 표시: 정수면 그대로, 아니면 불필요한 0을 뗀 소수. */
export function fmtQty(value: number | null | undefined): string {
  if (value === null || value === undefined) return '—'
  const rounded = Math.round(value * 100) / 100
  return Number.isInteger(rounded) ? String(rounded) : String(rounded)
}

/** 증감률(원값 비율) → 정수 % 문자열. CookingLog 요약처럼 서버 표기가 없는 곳 전용. */
export function fmtRatePercent(base: number | null, actual: number | null): string | null {
  if (base === null || actual === null || base === 0) return null
  const rate = Math.round(((actual - base) / base) * 100)
  return `${rate > 0 ? '+' : ''}${rate}%`
}

export function fmtDateTime(iso: string | null | undefined): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' })
}

export function fmtDate(iso: string | null | undefined): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleDateString('ko-KR', { dateStyle: 'medium' })
}

/** datetime-local 입력값(로컬) ↔ ISO 문자열 변환. */
export function toLocalInputValue(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function fromLocalInputValue(value: string): string {
  // 서버는 LocalDateTime을 받으므로 타임존 없는 문자열 그대로 보낸다.
  return value.length === 16 ? `${value}:00` : value
}
