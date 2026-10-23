import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { FormError } from '../components/States'

// SC-02 로그인.
// - INVALID_CREDENTIALS는 어느 필드가 틀렸는지 구분하지 않고 폼 상단에 한 번만 안내한다.
// - 회원가입·비밀번호 재설정에서 넘어온 안내 문구(state.message)를 상단에 표시한다.
export default function Login() {
  const navigate = useNavigate()
  const location = useLocation()
  const { login } = useAuth()

  const state = location.state as { from?: string; message?: string } | null
  const notice = state?.message ?? null
  const from = state?.from ?? null

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (submitting) return
    setError(null)
    setSubmitting(true)
    try {
      await login(email.trim(), password)
      navigate(from && from !== '/login' ? from : '/', { replace: true })
    } catch (err) {
      if (err instanceof ApiError && err.code === 'INVALID_CREDENTIALS') {
        setError('이메일 또는 비밀번호가 올바르지 않습니다')
      } else if (err instanceof ApiError) {
        setError(err.message)
      } else {
        setError('로그인에 실패했습니다. 다시 시도해 주세요.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page">
      <h1>로그인</h1>
      {notice && (
        <div className="block-notice" role="note">
          {notice}
        </div>
      )}
      <form onSubmit={handleSubmit} noValidate>
        <FormError message={error} />
        <div className="field">
          <label htmlFor="login-email">이메일</label>
          <input
            id="login-email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>
        <div className="field">
          <label htmlFor="login-password">비밀번호</label>
          <input
            id="login-password"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </div>
        <button type="submit" className="btn primary block" disabled={submitting}>
          {submitting ? '로그인 중…' : '로그인'}
        </button>
      </form>
      <div className="row between">
        <Link to="/signup">회원가입</Link>
        <Link to="/reset-password">비밀번호 재설정</Link>
      </div>
    </div>
  )
}
