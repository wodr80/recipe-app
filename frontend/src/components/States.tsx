import { BLOCK_REASON_MESSAGE } from '../lib/labels'

// 공통 상태 규격 (상세 설계 2단계 20쪽): 로딩/빈 상태/에러/차단 안내.

export function LoadingBlock() {
  return (
    <div className="state-block" aria-busy="true">
      <div className="skeleton skeleton-line" />
      <div className="skeleton skeleton-line short" />
      <div className="skeleton skeleton-card" />
    </div>
  )
}

export function EmptyState({
  message,
  actionLabel,
  onAction,
}: {
  message: string
  actionLabel?: string
  onAction?: () => void
}) {
  return (
    <div className="state-block empty">
      <p>{message}</p>
      {actionLabel && onAction && (
        <button type="button" className="btn primary" onClick={onAction}>
          {actionLabel}
        </button>
      )}
    </div>
  )
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="state-block error" role="alert">
      <p>{message}</p>
      {onRetry && (
        <button type="button" className="btn" onClick={onRetry}>
          다시 시도
        </button>
      )}
    </div>
  )
}

/** 분석 차단 안내: 에러가 아니라 제한 상태로 표시한다. */
export function BlockNotice({ blockReason }: { blockReason: string | null }) {
  if (!blockReason || blockReason === 'NONE') return null
  const message = BLOCK_REASON_MESSAGE[blockReason] ?? '일부 조건이 맞지 않아 점수 비교 없이 비율만 보여줍니다.'
  return (
    <div className="block-notice" role="note">
      {message}
    </div>
  )
}

/**
 * 수집 실패 통일 규격 (상세 설계 2단계 16쪽): 사유 1줄 + 대안 버튼 정확히 2개.
 * MVP에서는 서버 자동 추출이 없어 실제로 뜨는 경로는 없지만, 화면 계약으로 컴포넌트를 확정해 둔다.
 */
export function CollectionFailure({
  reason,
  onPaste,
  onManual,
}: {
  reason: string
  onPaste: () => void
  onManual: () => void
}) {
  return (
    <div className="collection-failure" role="alert">
      <p className="failure-reason">{reason}</p>
      <div className="failure-actions">
        <button type="button" className="btn primary" onClick={onPaste}>
          텍스트 붙여넣기
        </button>
        <button type="button" className="btn" onClick={onManual}>
          직접 입력
        </button>
      </div>
    </div>
  )
}

export function FormError({ message }: { message: string | null }) {
  if (!message) return null
  return (
    <div className="form-error" role="alert">
      {message}
    </div>
  )
}
