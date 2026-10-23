import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '../lib/api'
import { useAuth } from '../lib/auth'
import { FormError } from '../components/States'

const KNOWN_FIELDS = ['email', 'password', 'displayName'] as const
type KnownField = (typeof KNOWN_FIELDS)[number]

// SC-03 회원가입.
// - 약관에 동의하지 않으면 제출할 수 없다(버튼 비활성 + 안내 문구).
// - DUPLICATE_EMAIL(409)은 이메일 필드 아래에, VALIDATION_FAILED는 details의
//   필드별 메시지를 해당 필드 아래에 표시한다. 필드로 나눌 수 없으면 폼 오류로 표시한다.
export default function Signup() {
  const navigate = useNavigate()
  const { signup } = useAuth()

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [agreed, setAgreed] = useState(false)
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<KnownField, string>>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (submitting || !agreed) return
    setFieldErrors({})
    setFormError(null)
    setSubmitting(true)
    try {
      await signup(email.trim(), password, displayName.trim())
      navigate('/login', {
        replace: true,
        state: { message: '회원가입이 완료되었습니다. 로그인해 주세요.' },
      })
    } catch (err) {
      if (err instanceof ApiError && (err.code === 'DUPLICATE_EMAIL' || err.status === 409)) {
        setFieldErrors({ email: '이미 가입된 이메일입니다' })
      } else if (err instanceof ApiError && err.code === 'VALIDATION_FAILED') {
        const details = err.details ?? {}
        const next: Partial<Record<KnownField, string>> = {}
        for (const field of KNOWN_FIELDS) {
          const value = details[field]
          if (typeof value === 'string' && value) next[field] = value
        }
        if (Object.keys(next).length > 0) {
          setFieldErrors(next)
        } else {
          setFormError(err.message)
        }
      } else if (err instanceof ApiError) {
        setFormError(err.message)
      } else {
        setFormError('회원가입에 실패했습니다. 다시 시도해 주세요.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page">
      <h1>회원가입</h1>
      <form onSubmit={handleSubmit} noValidate>
        <FormError message={formError} />
        <div className="field">
          <label htmlFor="signup-email">
            이메일 <span className="required">*</span>
          </label>
          <input
            id="signup-email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
          {fieldErrors.email && <p className="field-error">{fieldErrors.email}</p>}
        </div>
        <div className="field">
          <label htmlFor="signup-password">
            비밀번호 <span className="required">*</span>
          </label>
          <input
            id="signup-password"
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
          {fieldErrors.password && <p className="field-error">{fieldErrors.password}</p>}
        </div>
        <div className="field">
          <label htmlFor="signup-display-name">
            표시 이름 <span className="required">*</span>
          </label>
          <input
            id="signup-display-name"
            type="text"
            autoComplete="nickname"
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            required
          />
          {fieldErrors.displayName && (
            <p className="field-error">{fieldErrors.displayName}</p>
          )}
        </div>
        <div className="field">
          <label className="row" style={{ fontWeight: 400 }}>
            <input
              type="checkbox"
              checked={agreed}
              onChange={(e) => setAgreed(e.target.checked)}
              style={{ width: 'auto' }}
            />
            <span>서비스 이용약관과 개인정보 처리방침에 동의합니다</span>
          </label>
          {!agreed && <p className="hint">약관에 동의해야 가입할 수 있습니다.</p>}
        </div>
        <button
          type="submit"
          className="btn primary block"
          disabled={submitting || !agreed}
        >
          {submitting ? '가입 중…' : '회원가입'}
        </button>
      </form>
      <p className="small muted">
        이미 계정이 있으신가요? <Link to="/login">로그인</Link>
      </p>
    </div>
  )
}
