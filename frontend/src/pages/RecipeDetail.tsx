import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import { CATEGORY_LABEL, STATUS_LABEL, UNIT_LABEL } from '../lib/labels'
import { fmtDateTime, fmtQty } from '../lib/format'
import { clearCookDraft, loadCookDraft, type CookDraft } from '../lib/local'
import type {
  LogResponse,
  PageResponse,
  RecipeDetailResponse,
  RecipeResponse,
  VersionDetail,
} from '../lib/types'
import { EmptyState, ErrorState, FormError, LoadingBlock } from '../components/States'

function VersionView({ version }: { version: VersionDetail }) {
  const ingredients = [...version.ingredients].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
  const steps = [...version.steps].sort((a, b) => a.stepNo - b.stepNo)
  return (
    <div className="card">
      <div className="kv">
        <span>카테고리</span>
        <span>{CATEGORY_LABEL[version.category] ?? version.category}</span>
      </div>
      <div className="kv">
        <span>주재료 중량</span>
        <span>{version.mainWeightG != null ? `${fmtQty(version.mainWeightG)}g` : '—'}</span>
      </div>
      <div className="kv">
        <span>인분</span>
        <span>{version.servingCount != null ? version.servingCount : '—'}</span>
      </div>

      <h3>재료</h3>
      {ingredients.length === 0 ? (
        <p className="muted small">등록된 재료가 없습니다.</p>
      ) : (
        ingredients.map((ing) => (
          <div className="kv" key={ing.id}>
            <span>
              {ing.ingredientName}
              {ing.isMain && (
                <>
                  {' '}
                  <span className="badge">주재료</span>
                </>
              )}
            </span>
            <span>
              {ing.quantity != null
                ? `${fmtQty(ing.quantity)}${ing.unit ? ` ${UNIT_LABEL[ing.unit] ?? ing.unit}` : ''}`
                : (ing.originalText ?? '—')}
            </span>
          </div>
        ))
      )}

      <h3>조리 순서</h3>
      {steps.length === 0 ? (
        <p className="muted small">등록된 순서가 없습니다.</p>
      ) : (
        steps.map((step) => (
          <p key={step.id}>
            {step.stepNo}. {step.content}
          </p>
        ))
      )}
    </div>
  )
}

/** SC-06: 레시피 상세. */
export default function RecipeDetail() {
  const { id } = useParams()
  const recipeId = Number(id)
  const navigate = useNavigate()

  const [detail, setDetail] = useState<RecipeDetailResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [notFound, setNotFound] = useState(false)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [recentLogs, setRecentLogs] = useState<LogResponse[]>([])
  const [cookDraft, setCookDraft] = useState<CookDraft | null>(null)

  const [actionError, setActionError] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [confirmNotice, setConfirmNotice] = useState<string | null>(null)
  const [showAutoConfirmModal, setShowAutoConfirmModal] = useState(false)
  const [autoConfirmBlocked, setAutoConfirmBlocked] = useState(false)

  const [editing, setEditing] = useState(false)
  const [editTitle, setEditTitle] = useState('')
  const [editTags, setEditTags] = useState('')
  const [editError, setEditError] = useState<string | null>(null)
  const [editConflict, setEditConflict] = useState(false)
  const [savingEdit, setSavingEdit] = useState(false)

  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
  const [deleting, setDeleting] = useState(false)

  const load = useCallback(async () => {
    if (!Number.isFinite(recipeId) || recipeId <= 0) {
      setNotFound(true)
      setLoading(false)
      return
    }
    setLoading(true)
    setLoadError(null)
    setNotFound(false)
    try {
      const res = await api.get<RecipeDetailResponse>(`/recipes/${recipeId}`)
      setDetail(res)
      setCookDraft(loadCookDraft(recipeId))
      // 최근 기록은 부가 정보라 실패해도 상세 자체는 보여준다.
      try {
        const logs = await api.get<PageResponse<LogResponse>>(
          `/recipes/${recipeId}/cooking-logs?page=0&size=3`,
        )
        setRecentLogs(logs.content)
      } catch {
        setRecentLogs([])
      }
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        setNotFound(true)
      } else {
        setLoadError(e instanceof ApiError ? e.message : '레시피를 불러오지 못했습니다.')
      }
    } finally {
      setLoading(false)
    }
  }, [recipeId])

  useEffect(() => {
    void load()
  }, [load])

  async function handleConfirm() {
    setConfirming(true)
    setActionError(null)
    setConfirmNotice(null)
    try {
      const res = await api.post<RecipeDetailResponse>(`/recipes/${recipeId}/confirm`)
      setDetail(res)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'MAIN_WEIGHT_REQUIRED') {
        // 서버 안내를 그대로 보여주고 이어서 작성으로 유도한다.
        setConfirmNotice(e.message)
      } else if (e instanceof ApiError) {
        setActionError(e.message)
      } else {
        setActionError('기준 확정에 실패했습니다. 다시 시도해 주세요.')
      }
    } finally {
      setConfirming(false)
    }
  }

  function handleDraftCookStart() {
    const draft = detail?.draftVersion
    // 선행 검증: 볶음·구이인데 주재료 중량이 없으면 자동 확정할 수 없다.
    if (draft && draft.category === 'STIR_FRY_GRILL' && draft.mainWeightG == null) {
      setAutoConfirmBlocked(true)
      return
    }
    setAutoConfirmBlocked(false)
    setShowAutoConfirmModal(true)
  }

  function startEdit() {
    if (!detail) return
    setEditTitle(detail.title)
    setEditTags(detail.tags.join(', '))
    setEditError(null)
    setEditConflict(false)
    setEditing(true)
  }

  async function saveEdit() {
    if (!detail) return
    if (!editTitle.trim()) {
      setEditError('제목을 입력해 주세요.')
      return
    }
    setSavingEdit(true)
    setEditError(null)
    setEditConflict(false)
    try {
      const tags = editTags
        .split(',')
        .map((t) => t.trim())
        .filter((t) => t.length > 0)
      const res = await api.patch<RecipeResponse>(`/recipes/${recipeId}`, {
        title: editTitle.trim(),
        tags,
        lockVersion: detail.lockVersion,
      })
      // PATCH 응답은 버전 상세를 포함하지 않으므로 기존 상세에 기본 정보만 병합한다.
      setDetail({ ...detail, ...res })
      setEditing(false)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'VERSION_CONFLICT') {
        setEditError('다른 곳에서 먼저 수정됐습니다.')
        setEditConflict(true)
      } else if (e instanceof ApiError) {
        setEditError(e.message)
      } else {
        setEditError('수정에 실패했습니다. 다시 시도해 주세요.')
      }
    } finally {
      setSavingEdit(false)
    }
  }

  async function handleDelete() {
    setDeleting(true)
    setActionError(null)
    try {
      await api.del(`/recipes/${recipeId}`)
      navigate('/library')
    } catch (e) {
      setActionError(e instanceof ApiError ? e.message : '삭제에 실패했습니다. 다시 시도해 주세요.')
      setShowDeleteConfirm(false)
      setDeleting(false)
    }
  }

  if (loading) return <LoadingBlock />
  if (notFound) {
    return (
      <div className="page">
        <EmptyState message="찾을 수 없는 레시피입니다." actionLabel="저장함으로" onAction={() => navigate('/library')} />
      </div>
    )
  }
  if (loadError || !detail) {
    return (
      <div className="page">
        <ErrorState message={loadError ?? '레시피를 불러오지 못했습니다.'} onRetry={() => void load()} />
      </div>
    )
  }

  const displayVersion =
    detail.status === 'READY' ? detail.currentVersion : detail.status === 'DRAFT' ? detail.draftVersion : null

  return (
    <div className="page">
      <div className="page-head">
        <h1>{detail.title}</h1>
        <span className="badge">{STATUS_LABEL[detail.status] ?? detail.status}</span>
      </div>

      {detail.sourceUrl && (
        <p className="small">
          출처:{' '}
          <a href={detail.sourceUrl} target="_blank" rel="noreferrer">
            {detail.sourceUrl}
          </a>
        </p>
      )}
      {detail.tags.length > 0 && (
        <div className="row wrap">
          {detail.tags.map((tag) => (
            <span key={tag} className="tag">
              {tag}
            </span>
          ))}
        </div>
      )}

      {cookDraft && (
        <div className="block-notice">
          <p>작성 중인 조리 기록이 있습니다</p>
          <div className="row">
            <Link className="btn small primary" to={`/recipes/${recipeId}/cook`}>
              이어쓰기
            </Link>
            <button
              type="button"
              className="btn small"
              onClick={() => {
                clearCookDraft(recipeId)
                setCookDraft(null)
              }}
            >
              버리기
            </button>
          </div>
        </div>
      )}

      <FormError message={actionError} />

      {confirmNotice && (
        <div className="block-notice">
          <p>{confirmNotice}</p>
          <div className="row">
            <Link className="btn small" to={`/recipes/${recipeId}/structure`}>
              이어서 작성
            </Link>
            <button type="button" className="link-btn" onClick={() => setConfirmNotice(null)}>
              닫기
            </button>
          </div>
        </div>
      )}

      {autoConfirmBlocked && (
        <div className="block-notice">
          <p>주재료 중량을 먼저 입력해 주세요</p>
          <div className="row">
            <Link className="btn small" to={`/recipes/${recipeId}/structure`}>
              이어서 작성
            </Link>
            <button type="button" className="link-btn" onClick={() => setAutoConfirmBlocked(false)}>
              닫기
            </button>
          </div>
        </div>
      )}

      <div className="row wrap">
        {detail.status === 'URL_ONLY' && (
          <Link className="btn primary" to={`/recipes/${recipeId}/structure`}>
            구조화하기
          </Link>
        )}
        {detail.status === 'DRAFT' && (
          <>
            <Link className="btn" to={`/recipes/${recipeId}/structure`}>
              이어서 작성
            </Link>
            <button type="button" className="btn" disabled={confirming} onClick={() => void handleConfirm()}>
              {confirming ? '확정 중…' : '기준 확정하기'}
            </button>
            <button type="button" className="btn primary" onClick={handleDraftCookStart}>
              요리 시작
            </button>
          </>
        )}
        {detail.status === 'READY' && (
          <>
            <Link className="btn primary" to={`/recipes/${recipeId}/cook`}>
              요리 시작
            </Link>
            <Link className="btn" to={`/recipes/${recipeId}/versions`}>
              기준 개정
            </Link>
            <Link className="btn" to={`/recipes/${recipeId}/versions`}>
              버전 목록
            </Link>
          </>
        )}
      </div>

      {detail.status === 'READY' && <h2>기준 레시피{detail.currentVersionNo != null ? ` (v${detail.currentVersionNo})` : ''}</h2>}
      {detail.status === 'DRAFT' && <h2>작성 중인 초안</h2>}
      {displayVersion ? (
        <VersionView version={displayVersion} />
      ) : (
        <p className="muted">
          {detail.status === 'URL_ONLY'
            ? '아직 구조화된 내용이 없습니다. 구조화하기에서 재료를 입력해 주세요.'
            : '아직 작성된 내용이 없습니다.'}
        </p>
      )}

      <h2>최근 조리 기록</h2>
      {recentLogs.length === 0 ? (
        <p className="muted">아직 조리 기록이 없습니다.</p>
      ) : (
        <div className="card-list">
          {recentLogs.map((log) => (
            <div
              key={log.id}
              className="card clickable"
              onClick={() => navigate(`/logs/${log.id}`)}
            >
              <div className="row between">
                <span className="title">{fmtDateTime(log.cookedAt)}</span>
                {log.recipeVersionNo != null && <span className="badge gray">기준 v{log.recipeVersionNo}</span>}
              </div>
              {log.memo && <p className="small muted">{log.memo}</p>}
            </div>
          ))}
        </div>
      )}

      <hr className="divider" />

      {editing ? (
        <div>
          <h2>제목·태그 수정</h2>
          <div className="field">
            <label htmlFor="recipe-edit-title">제목</label>
            <input
              id="recipe-edit-title"
              type="text"
              value={editTitle}
              onChange={(e) => setEditTitle(e.target.value)}
            />
          </div>
          <div className="field">
            <label htmlFor="recipe-edit-tags">태그</label>
            <input
              id="recipe-edit-tags"
              type="text"
              value={editTags}
              onChange={(e) => setEditTags(e.target.value)}
              placeholder="쉼표로 구분"
            />
          </div>
          <FormError message={editError} />
          {editConflict && (
            <div className="row">
              <button
                type="button"
                className="btn"
                onClick={() => {
                  setEditing(false)
                  void load()
                }}
              >
                새로고침
              </button>
            </div>
          )}
          <div className="row">
            <button type="button" className="btn primary" disabled={savingEdit} onClick={() => void saveEdit()}>
              {savingEdit ? '저장 중…' : '저장'}
            </button>
            <button type="button" className="btn" disabled={savingEdit} onClick={() => setEditing(false)}>
              취소
            </button>
          </div>
        </div>
      ) : (
        <div className="row wrap">
          <button type="button" className="btn small" onClick={startEdit}>
            제목·태그 수정
          </button>
          <button type="button" className="btn small danger" onClick={() => setShowDeleteConfirm(true)}>
            레시피 삭제
          </button>
        </div>
      )}

      {showAutoConfirmModal && (
        <div className="modal-backdrop">
          <div className="modal" role="dialog" aria-modal="true">
            <p>
              지금 입력한 내용을 기준 레시피 v1로 확정하고 요리를 시작할까요? 확정한 기준은 나중에
              새 버전으로만 고칠 수 있습니다
            </p>
            <div className="modal-actions">
              <button type="button" className="btn" onClick={() => setShowAutoConfirmModal(false)}>
                취소
              </button>
              <button
                type="button"
                className="btn primary"
                onClick={() => {
                  // 실제 confirm-and-cook 호출은 조리 입력 제출 시점에 일어난다.
                  // Cook 화면이 DRAFT 상태를 보고 처리하므로, 여기서는 화면 이동만 한다.
                  setShowAutoConfirmModal(false)
                  navigate(`/recipes/${recipeId}/cook`)
                }}
              >
                확정하고 시작
              </button>
            </div>
          </div>
        </div>
      )}

      {showDeleteConfirm && (
        <div className="modal-backdrop">
          <div className="modal" role="dialog" aria-modal="true">
            <p>이 레시피를 삭제할까요? 삭제하면 되돌릴 수 없습니다.</p>
            <div className="modal-actions">
              <button type="button" className="btn" disabled={deleting} onClick={() => setShowDeleteConfirm(false)}>
                취소
              </button>
              <button type="button" className="btn danger" disabled={deleting} onClick={() => void handleDelete()}>
                {deleting ? '삭제 중…' : '삭제'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
