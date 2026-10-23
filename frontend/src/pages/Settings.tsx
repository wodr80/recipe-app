import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { MeResponse } from '../lib/types'
import { useAuth } from '../lib/auth'
import { FormError, LoadingBlock } from '../components/States'

// SC-18 계정 설정: 표시 이름 수정, 로그아웃, 계정 삭제 요청.
// 삭제는 "요청 접수"까지만 안내하고, 실제 삭제 시점은 약속하지 않는다.
export default function Settings() {
  const navigate = useNavigate()
  const { me, loading, logout, refreshMe } = useAuth()

  const [displayName, setDisplayName] = useState('')
  const [nameError, setNameError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [savedMessage, setSavedMessage] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [loggingOut, setLoggingOut] = useState(false)

  const [showDeleteModal, setShowDeleteModal] = useState(false)
  const [deleteError, setDeleteError] = useState<string | null>(null)
  const [deleting, setDeleting] = useState(false)

  useEffect(() => {
    if (me) setDisplayName(me.displayName)
  }, [me])

  const handleSaveName = async (e: FormEvent) => {
    e.preventDefault()
    if (saving) return
    const trimmed = displayName.trim()
    if (!trimmed) {
      setNameError('표시 이름을 입력해 주세요.')
      return
    }
    setNameError(null)
    setFormError(null)
    setSavedMessage(null)
    setSaving(true)
    try {
      await api.patch<MeResponse>('/me', { displayName: trimmed })
      await refreshMe()
      setSavedMessage('표시 이름을 저장했습니다.')
    } catch (err) {
      if (err instanceof ApiError && err.code === 'VALIDATION_FAILED') {
        const detail = err.details?.displayName
        if (typeof detail === 'string' && detail) {
          setNameError(detail)
        } else {
          setFormError(err.message)
        }
      } else if (err instanceof ApiError) {
        setFormError(err.message)
      } else {
        setFormError('저장에 실패했습니다. 다시 시도해 주세요.')
      }
    } finally {
      setSaving(false)
    }
  }

  const handleLogout = async () => {
    if (loggingOut) return
    setLoggingOut(true)
    try {
      await logout()
    } finally {
      navigate('/login', { replace: true })
    }
  }

  const handleDeleteRequest = async () => {
    if (deleting) return
    setDeleteError(null)
    setDeleting(true)
    try {
      await api.post<{ status: string }>('/me/delete-request')
      await logout()
      navigate('/login', {
        replace: true,
        state: { message: '계정 삭제 요청이 접수되었습니다.' },
      })
    } catch (err) {
      setDeleteError(
        err instanceof ApiError ? err.message : '삭제 요청에 실패했습니다. 다시 시도해 주세요.',
      )
    } finally {
      setDeleting(false)
    }
  }

  if (loading) {
    return (
      <div className="page">
        <h1>계정 설정</h1>
        <LoadingBlock />
      </div>
    )
  }

  return (
    <div className="page">
      <h1>계정 설정</h1>

      <form onSubmit={handleSaveName} noValidate>
        <FormError message={formError} />
        {savedMessage && (
          <div className="block-notice" role="note">
            {savedMessage}
          </div>
        )}
        <div className="field">
          <label htmlFor="settings-display-name">표시 이름</label>
          <input
            id="settings-display-name"
            type="text"
            autoComplete="nickname"
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
          />
          {nameError && <p className="field-error">{nameError}</p>}
        </div>
        {me && <p className="hint">이메일: {me.email}</p>}
        <button type="submit" className="btn primary block" disabled={saving}>
          {saving ? '저장 중…' : '표시 이름 저장'}
        </button>
      </form>

      <hr className="divider" />

      <button
        type="button"
        className="btn block"
        onClick={() => void handleLogout()}
        disabled={loggingOut}
      >
        {loggingOut ? '로그아웃 중…' : '로그아웃'}
      </button>

      <hr className="divider" />

      <h2>계정 삭제</h2>
      <p className="small muted">
        계정 삭제를 요청하면 접수 후 안내에 따라 처리됩니다. 저장한 레시피와 조리 기록도 함께
        삭제 대상이 됩니다.
      </p>
      <button
        type="button"
        className="btn danger block"
        onClick={() => {
          setDeleteError(null)
          setShowDeleteModal(true)
        }}
      >
        계정 삭제 요청
      </button>

      {showDeleteModal && (
        <div className="modal-backdrop" role="presentation">
          <div className="modal" role="dialog" aria-modal="true" aria-label="계정 삭제 요청 확인">
            <h3>계정 삭제를 요청하시겠습니까?</h3>
            <p className="small">
              요청이 접수되면 이 계정으로 더 이상 로그인할 수 없게 될 수 있습니다. 저장한
              레시피와 조리 기록도 삭제 대상이 됩니다.
            </p>
            <FormError message={deleteError} />
            <div className="modal-actions">
              <button
                type="button"
                className="btn"
                onClick={() => setShowDeleteModal(false)}
                disabled={deleting}
              >
                취소
              </button>
              <button
                type="button"
                className="btn danger"
                onClick={() => void handleDeleteRequest()}
                disabled={deleting}
              >
                {deleting ? '요청 중…' : '삭제 요청'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
