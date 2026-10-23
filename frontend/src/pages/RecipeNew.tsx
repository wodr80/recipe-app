import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { RecipeDetailResponse } from '../lib/types'
import RecipeForm, { type RecipeFormValue } from '../components/RecipeForm'
import { FormError } from '../components/States'

/** SC-07: 직접 등록. 제목·태그 + RecipeForm → POST /recipes (DRAFT 생성). */
export default function RecipeNew() {
  const navigate = useNavigate()
  const [title, setTitle] = useState('')
  const [tagsInput, setTagsInput] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [networkFailed, setNetworkFailed] = useState(false)
  // 네트워크 실패 시 같은 입력값으로 다시 제출할 수 있도록 마지막 폼 값을 보관한다.
  const lastValueRef = useRef<RecipeFormValue | null>(null)

  async function doSubmit(value: RecipeFormValue) {
    if (!title.trim()) {
      setError('제목을 입력해 주세요.')
      return
    }
    lastValueRef.current = value
    setSubmitting(true)
    setError(null)
    setNetworkFailed(false)
    try {
      const tags = tagsInput
        .split(',')
        .map((t) => t.trim())
        .filter((t) => t.length > 0)
      const created = await api.post<RecipeDetailResponse>('/recipes', {
        title: title.trim(),
        category: value.category,
        mainIngredientId: value.mainIngredientId,
        mainWeightG: value.mainWeightG,
        servingCount: value.servingCount,
        sourceType: 'DIRECT',
        ingredients: value.ingredients,
        steps: value.steps,
        tags,
      })
      navigate(`/recipes/${created.id}`)
    } catch (e) {
      if (e instanceof ApiError) {
        if (e.code === 'NETWORK_ERROR') {
          setError('네트워크 연결을 확인해 주세요. 입력한 내용은 그대로 남아 있습니다.')
          setNetworkFailed(true)
        } else {
          setError(e.message)
        }
      } else {
        setError('저장에 실패했습니다. 다시 시도해 주세요.')
      }
      setSubmitting(false)
    }
  }

  return (
    <div className="page">
      <h1>새 레시피</h1>

      <div className="field">
        <label htmlFor="recipe-new-title">
          제목 <span className="required">*</span>
        </label>
        <input
          id="recipe-new-title"
          type="text"
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="예: 제육볶음"
        />
      </div>

      <div className="field">
        <label htmlFor="recipe-new-tags">태그</label>
        <input
          id="recipe-new-tags"
          type="text"
          value={tagsInput}
          onChange={(e) => setTagsInput(e.target.value)}
          placeholder="쉼표로 구분 (예: 매콤, 저녁)"
        />
      </div>

      <FormError message={error} />
      {networkFailed && lastValueRef.current && (
        <div className="row">
          <button
            type="button"
            className="btn"
            disabled={submitting}
            onClick={() => {
              if (lastValueRef.current) void doSubmit(lastValueRef.current)
            }}
          >
            다시 시도
          </button>
        </div>
      )}

      <RecipeForm
        submitLabel="레시피 저장"
        submitting={submitting}
        onSubmit={(value) => void doSubmit(value)}
      />
    </div>
  )
}
