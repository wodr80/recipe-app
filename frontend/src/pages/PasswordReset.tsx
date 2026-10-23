import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import { FormError } from '../components/States'

// SC-03 비밀번호 재설정.
// - ?token=이 없으면 이메일 입력 폼: 서버가 항상 같은 응답(202)을 주므로,
//   요청 결과와 무관하게 동일한 안내 문구를 보여 계정 존재 여부를 드러내지 않는다.
// - ?token=이 있으면 새 비밀번호 폼: 성공하면 로그인 화면으로 안내 문구와 함께 이동한다.
export default function PasswordReset() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token')

  if (token) {
    return <ResetConfirmForm token={token} />
  }
  return <ResetRequestForm />
}

function ResetRequestForm() {
  const [email, setEmail] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [sent, setSent] = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (submitting) return
    setSubmitting(true)
    try {
      await api.postPublic<void>('/auth/password-reset/request', { email: email.trim() })
    } catch {
      // 계정 존재 여부를 드러내지 않기 위해 실패해도 같은 안내를 표시한다.
    } finally {
      setSubmitting(false)
      setSent(true)
    }
  }

  if (sent) {
    return (
      <div className="page">
        <h1>비밀번호 재설정</h1>
        <div className="block-notice" role="note">
          입력한 이메일로 재설정 안내를 보냈습니다. 메일을 확인해 주세요
        </div>
        <p className="small muted">
          메일이 오지 않으면 스팸함을 확인하거나, 잠시 후 다시 시도해 주세요.
        </p>
        <Link to="/login">로그인으로 돌아가기</Link>
      </div>
    )
  }

  return (
    <div className="page">
      <h1>비밀번호 재설정</h1>
      <p className="muted">가입한 이메일을 입력하면 재설정 안내 메일을 보내드립니다.</p>
      <form onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label htmlFor="reset-email">이메일</label>
          <input
            id="reset-email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>
        <button type="submit" className="btn primary block" disabled={submitting}>
          {submitting ? '보내는 중…' : '재설정 안내 보내기'}
        </button>
      </form>
      <p className="small muted">
        <Link to="/login">로그인으로 돌아가기</Link>
      </p>
    </div>
  )
}

function ResetConfirmForm({ token }: { token: string }) {
  const navigate = useNavigate()
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (submitting) return
    if (newPassword !== confirmPassword) {
      setError('새 비밀번호와 확인 입력이 일치하지 않습니다.')
      return
    }
    setError(null)
    setSubmitting(true)
    try {
      await api.postPublic<void>('/auth/password-reset/confirm', { token, newPassword })
      navigate('/login', {
        replace: true,
        state: { message: '비밀번호가 변경되었습니다. 새 비밀번호로 로그인해 주세요.' },
      })
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message)
      } else {
        setError('비밀번호 변경에 실패했습니다. 다시 시도해 주세요.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page">
      <h1>새 비밀번호 설정</h1>
      <form onSubmit={handleSubmit} noValidate>
        <FormError message={error} />
        <div className="field">
          <label htmlFor="reset-new-password">
            새 비밀번호 <span className="required">*</span>
          </label>
          <input
            id="reset-new-password"
            type="password"
            autoComplete="new-password"
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            required
          />
        </div>
        <div className="field">
          <label htmlFor="reset-confirm-password">
            새 비밀번호 확인 <span className="required">*</span>
          </label>
          <input
            id="reset-confirm-password"
            type="password"
            autoComplete="new-password"
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            required
          />
        </div>
        <button type="submit" className="btn primary block" disabled={submitting}>
          {submitting ? '변경 중…' : '비밀번호 변경'}
        </button>
      </form>
      <p className="small muted">
        링크가 만료됐다면 <Link to="/reset-password">재설정 안내를 다시 요청</Link>해 주세요.
      </p>
    </div>
  )
}
