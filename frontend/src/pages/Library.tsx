import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { PageResponse, RecipeResponse, RecipeStatus } from '../lib/types'
import { STATUS_LABEL } from '../lib/labels'
import { fmtDateTime } from '../lib/format'
import { EmptyState, ErrorState, LoadingBlock } from '../components/States'

// SC-05 저장함: 제목 검색 + 상태 필터 + 태그 필터 + [더 보기] 누적 페이지네이션.
// 태그 칩은 지금까지 불러온 항목들에 등장한 태그를 모아 만든다.

const PAGE_SIZE = 20

type StatusFilter = '' | RecipeStatus

const STATUS_FILTERS: { value: StatusFilter; label: string }[] = [
  { value: '', label: '전체' },
  { value: 'READY', label: STATUS_LABEL.READY },
  { value: 'DRAFT', label: STATUS_LABEL.DRAFT },
  { value: 'URL_ONLY', label: STATUS_LABEL.URL_ONLY },
]

function errorMessage(err: unknown): string {
  return err instanceof ApiError ? err.message : '레시피 목록을 불러오지 못했습니다.'
}

export default function Library() {
  const navigate = useNavigate()

  const [query, setQuery] = useState('')
  const [debouncedQuery, setDebouncedQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('')
  const [selectedTag, setSelectedTag] = useState<string | null>(null)

  const [items, setItems] = useState<RecipeResponse[]>([])
  const [page, setPage] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const requestSeq = useRef(0)

  // 입력 후 잠시 멈추면 자동 검색한다(제출 버튼으로도 즉시 검색).
  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedQuery(query.trim()), 300)
    return () => window.clearTimeout(timer)
  }, [query])

  const buildPath = useCallback(
    (targetPage: number) => {
      const params = new URLSearchParams()
      params.set('page', String(targetPage))
      params.set('size', String(PAGE_SIZE))
      if (debouncedQuery) params.set('q', debouncedQuery)
      if (statusFilter) params.set('status', statusFilter)
      if (selectedTag) params.set('tag', selectedTag)
      return `/recipes?${params.toString()}`
    },
    [debouncedQuery, statusFilter, selectedTag],
  )

  const loadFirst = useCallback(async () => {
    const seq = ++requestSeq.current
    setLoading(true)
    setError(null)
    try {
      const res = await api.get<PageResponse<RecipeResponse>>(buildPath(0))
      if (seq !== requestSeq.current) return
      setItems(res.content)
      setPage(res.page)
      setTotalElements(res.totalElements)
    } catch (err) {
      if (seq !== requestSeq.current) return
      setItems([])
      setTotalElements(0)
      setError(errorMessage(err))
    } finally {
      if (seq === requestSeq.current) setLoading(false)
    }
  }, [buildPath])

  useEffect(() => {
    void loadFirst()
  }, [loadFirst])

  const handleLoadMore = async () => {
    if (loadingMore || loading) return
    setLoadingMore(true)
    setError(null)
    try {
      const res = await api.get<PageResponse<RecipeResponse>>(buildPath(page + 1))
      setItems((prev) => [...prev, ...res.content])
      setPage(res.page)
      setTotalElements(res.totalElements)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoadingMore(false)
    }
  }

  const handleSearchSubmit = (e: FormEvent) => {
    e.preventDefault()
    setDebouncedQuery(query.trim())
  }

  const availableTags = useMemo(() => {
    const tags = new Set<string>()
    for (const item of items) {
      for (const tag of item.tags) tags.add(tag)
    }
    return [...tags].sort((a, b) => a.localeCompare(b, 'ko'))
  }, [items])

  const hasFilter = debouncedQuery !== '' || statusFilter !== '' || selectedTag !== null
  const hasMore = items.length < totalElements

  return (
    <div className="page">
      <div className="page-head">
        <h1>저장함</h1>
      </div>
      <div className="row">
        <Link to="/recipes/new" className="btn primary" style={{ textDecoration: 'none' }}>
          직접 등록
        </Link>
        <Link to="/recipes/url-new" className="btn" style={{ textDecoration: 'none' }}>
          URL 등록
        </Link>
      </div>

      <form className="search-row" onSubmit={handleSearchSubmit} role="search">
        <input
          type="search"
          placeholder="제목으로 검색"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          aria-label="제목 검색"
        />
        <button type="submit" className="btn">
          검색
        </button>
      </form>

      <div className="row wrap" role="group" aria-label="상태 필터">
        {STATUS_FILTERS.map((filter) => (
          <span key={filter.label} className="chips">
            <button
              type="button"
              className={statusFilter === filter.value ? 'chip selected' : 'chip'}
              onClick={() => setStatusFilter(filter.value)}
            >
              {filter.label}
            </button>
          </span>
        ))}
      </div>

      {availableTags.length > 0 && (
        <div className="row wrap" role="group" aria-label="태그 필터">
          <span className="chips">
            <button
              type="button"
              className={selectedTag === null ? 'chip selected' : 'chip'}
              onClick={() => setSelectedTag(null)}
            >
              전체 태그
            </button>
          </span>
          {availableTags.map((tag) => (
            <span key={tag} className="chips">
              <button
                type="button"
                className={selectedTag === tag ? 'chip selected' : 'chip'}
                onClick={() => setSelectedTag(selectedTag === tag ? null : tag)}
              >
                {tag}
              </button>
            </span>
          ))}
        </div>
      )}

      {loading ? (
        <LoadingBlock />
      ) : error && items.length === 0 ? (
        <ErrorState message={error} onRetry={() => void loadFirst()} />
      ) : items.length === 0 ? (
        hasFilter ? (
          <EmptyState
            message="조건에 맞는 레시피가 없습니다"
            actionLabel="필터 초기화"
            onAction={() => {
              setQuery('')
              setDebouncedQuery('')
              setStatusFilter('')
              setSelectedTag(null)
            }}
          />
        ) : (
          <EmptyState
            message="아직 저장한 레시피가 없습니다"
            actionLabel="레시피 등록"
            onAction={() => navigate('/recipes/new')}
          />
        )
      ) : (
        <>
          <div className="card-list">
            {items.map((recipe) => (
              <div
                key={recipe.id}
                className="card clickable"
                role="button"
                tabIndex={0}
                onClick={() => navigate(`/recipes/${recipe.id}`)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') navigate(`/recipes/${recipe.id}`)
                }}
              >
                <div className="row between">
                  <span className="title">{recipe.title}</span>
                  <span className={recipe.status === 'URL_ONLY' ? 'badge' : 'badge gray'}>
                    {STATUS_LABEL[recipe.status] ?? recipe.status}
                  </span>
                </div>
                {recipe.status === 'URL_ONLY' && (
                  <p className="small">
                    <span className="badge">구조화 필요</span>
                  </p>
                )}
                <p className="small muted">{fmtDateTime(recipe.updatedAt)} 저장</p>
                {recipe.tags.length > 0 && (
                  <div className="row wrap">
                    {recipe.tags.map((tag) => (
                      <span key={tag} className="tag">
                        {tag}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            ))}
          </div>
          {error && <ErrorState message={error} onRetry={() => void handleLoadMore()} />}
          {hasMore && (
            <button
              type="button"
              className="btn block"
              onClick={() => void handleLoadMore()}
              disabled={loadingMore}
            >
              {loadingMore ? '불러오는 중…' : '더 보기'}
            </button>
          )}
        </>
      )}
    </div>
  )
}
