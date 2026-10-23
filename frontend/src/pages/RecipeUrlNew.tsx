import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { RecipeResponse } from '../lib/types'
import { FormError } from '../components/States'

/** SC-08: SNS URL 저장. POST /collections/url → URL_ONLY 레시피 생성. 서버 페치는 하지 않는다. */
export default function RecipeUrlNew() {
  const navigate = useNavigate()
  const [url, setUrl] = useState('')
  const [title, setTitle] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    const trimmedUrl = url.trim()
    if (!trimmedUrl) {
      setError('URL을 입력해 주세요.')
      return
    }
    try {
      // 형식만 가볍게 확인한다 (서버가 최종 검증한다).
      new URL(trimmedUrl)
    } catch {
      setError('올바른 URL 형식이 아닙니다.')
      return
    }
    setSubmitting(true)
    setError(null)
    try {
      const created = await api.post<RecipeResponse>('/collections/url', {
        url: trimmedUrl,
        ...(title.trim() ? { title: title.trim() } : {}),
      })
      navigate(`/recipes/${created.id}`)
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.code === 'NETWORK_ERROR' ? '네트워크 연결을 확인해 주세요.' : err.message)
      } else {
        setError('저장에 실패했습니다. 다시 시도해 주세요.')
      }
      setSubmitting(false)
    }
  }

  return (
    <div className="page">
      <h1>URL로 저장</h1>

      <div className="block-notice" role="note">
        이 출처는 링크와 제목만 저장되며, 재료 구조화는 붙여넣기가 필요합니다
      </div>

      <form onSubmit={handleSubmit}>
        <div className="field">
          <label htmlFor="recipe-url-value">
            URL <span className="required">*</span>
          </label>
          <input
            id="recipe-url-value"
            type="url"
            value={url}
            onChange={(e) => setUrl(e.target.value)}
            placeholder="https://…"
          />
        </div>

        <div className="field">
          <label htmlFor="recipe-url-title">제목 (선택)</label>
          <input
            id="recipe-url-title"
            type="text"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="비워 두면 나중에 정할 수 있습니다"
          />
        </div>

        <FormError message={error} />
        <button type="submit" className="btn primary block" disabled={submitting}>
          {submitting ? '저장 중…' : '저장'}
        </button>
      </form>
    </div>
  )
}
