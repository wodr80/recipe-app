import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../lib/api'
import type { LogResponse, PageResponse, RecipeResponse } from '../lib/types'
import { STATUS_LABEL } from '../lib/labels'
import { fmtDateTime } from '../lib/format'
import { EmptyState, ErrorState, LoadingBlock } from '../components/States'

// SC-04 홈: 최근 저장 / 최근 조리 / 자주 다시 만든 레시피 3개 섹션.
// 섹션마다 따로 불러오고, 한 섹션이 실패해도 다른 섹션은 그대로 보여준다(부분 실패 격리).
//
// [근사 구현] "자주 다시 만든 레시피" 전용 API가 없어서, 최근 조리 기록 100건을 받아
// recipeId 빈도를 집계해 상위 3개를 뽑고, 제목은 레시피 상세 조회로 채우는 방식으로 근사한다.
// 최근 100건 밖의 기록은 집계에 포함되지 않는다.

interface FrequentItem {
  recipe: RecipeResponse
  count: number
}

function errorMessage(err: unknown, fallback: string): string {
  return err instanceof ApiError ? err.message : fallback
}

async function fetchRecipeTitles(ids: number[]): Promise<Map<number, string>> {
  const unique = [...new Set(ids)]
  const titles = new Map<number, string>()
  const results = await Promise.allSettled(
    unique.map((id) => api.get<RecipeResponse>(`/recipes/${id}`)),
  )
  results.forEach((result, index) => {
    if (result.status === 'fulfilled') {
      titles.set(unique[index], result.value.title)
    }
  })
  return titles
}

export default function Home() {
  const navigate = useNavigate()

  const [recipes, setRecipes] = useState<RecipeResponse[] | null>(null)
  const [recipesError, setRecipesError] = useState<string | null>(null)
  const [recipesReload, setRecipesReload] = useState(0)

  const [logs, setLogs] = useState<LogResponse[] | null>(null)
  const [logTitles, setLogTitles] = useState<Map<number, string>>(new Map())
  const [logsError, setLogsError] = useState<string | null>(null)
  const [logsReload, setLogsReload] = useState(0)

  const [frequent, setFrequent] = useState<FrequentItem[] | null>(null)
  const [frequentError, setFrequentError] = useState<string | null>(null)
  const [frequentReload, setFrequentReload] = useState(0)

  const loadRecipes = useCallback(async () => {
    setRecipesError(null)
    try {
      const page = await api.get<PageResponse<RecipeResponse>>('/recipes?size=5')
      setRecipes(page.content)
    } catch (err) {
      setRecipes(null)
      setRecipesError(errorMessage(err, '최근 저장한 레시피를 불러오지 못했습니다.'))
    }
  }, [])

  const loadLogs = useCallback(async () => {
    setLogsError(null)
    try {
      const page = await api.get<PageResponse<LogResponse>>('/cooking-logs?size=5')
      setLogs(page.content)
      // LogResponse에는 레시피 제목이 없어, 표시용 제목을 레시피 조회로 채운다(실패 시 대체 문구).
      const titles = await fetchRecipeTitles(page.content.map((log) => log.recipeId))
      setLogTitles(titles)
    } catch (err) {
      setLogs(null)
      setLogsError(errorMessage(err, '최근 조리 기록을 불러오지 못했습니다.'))
    }
  }, [])

  const loadFrequent = useCallback(async () => {
    setFrequentError(null)
    try {
      const page = await api.get<PageResponse<LogResponse>>('/cooking-logs?size=100')
      const counts = new Map<number, number>()
      for (const log of page.content) {
        counts.set(log.recipeId, (counts.get(log.recipeId) ?? 0) + 1)
      }
      const topIds = [...counts.entries()]
        .sort((a, b) => b[1] - a[1])
        .slice(0, 3)
      const results = await Promise.allSettled(
        topIds.map(([id]) => api.get<RecipeResponse>(`/recipes/${id}`)),
      )
      const items: FrequentItem[] = []
      results.forEach((result, index) => {
        if (result.status === 'fulfilled') {
          items.push({ recipe: result.value, count: topIds[index][1] })
        }
      })
      setFrequent(items)
    } catch (err) {
      setFrequent(null)
      setFrequentError(errorMessage(err, '자주 만든 레시피를 불러오지 못했습니다.'))
    }
  }, [])

  useEffect(() => {
    void loadRecipes()
  }, [loadRecipes, recipesReload])

  useEffect(() => {
    void loadLogs()
  }, [loadLogs, logsReload])

  useEffect(() => {
    void loadFrequent()
  }, [loadFrequent, frequentReload])

  const hasNoRecipes = recipes !== null && recipes.length === 0

  return (
    <div className="page">
      <h1>홈</h1>

      {hasNoRecipes ? (
        <EmptyState
          message="아직 저장한 레시피가 없습니다"
          actionLabel="레시피 등록"
          onAction={() => navigate('/recipes/new')}
        />
      ) : (
        <>
          <section>
            <div className="page-head">
              <h2>최근 저장한 레시피</h2>
              <button type="button" className="link-btn" onClick={() => navigate('/library')}>
                저장함 보기
              </button>
            </div>
            {recipesError ? (
              <ErrorState
                message={recipesError}
                onRetry={() => setRecipesReload((v) => v + 1)}
              />
            ) : recipes === null ? (
              <LoadingBlock />
            ) : (
              <div className="card-list">
                {recipes.map((recipe) => (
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
            )}
          </section>

          <section>
            <div className="page-head">
              <h2>최근 조리 기록</h2>
              <button type="button" className="link-btn" onClick={() => navigate('/my/logs')}>
                내 기록 보기
              </button>
            </div>
            {logsError ? (
              <ErrorState message={logsError} onRetry={() => setLogsReload((v) => v + 1)} />
            ) : logs === null ? (
              <LoadingBlock />
            ) : logs.length === 0 ? (
              <p className="muted">아직 조리 기록이 없습니다.</p>
            ) : (
              <div className="card-list">
                {logs.map((log) => (
                  <div
                    key={log.id}
                    className="card clickable"
                    role="button"
                    tabIndex={0}
                    onClick={() => navigate(`/logs/${log.id}`)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') navigate(`/logs/${log.id}`)
                    }}
                  >
                    <div className="row between">
                      <span className="title">
                        {logTitles.get(log.recipeId) ?? '레시피 제목을 불러올 수 없습니다'}
                      </span>
                      {log.recipeVersionNo != null && (
                        <span className="badge gray">v{log.recipeVersionNo} 기준</span>
                      )}
                    </div>
                    <p className="small muted">{fmtDateTime(log.cookedAt)} 조리</p>
                    {log.memo && <p className="small">{log.memo}</p>}
                  </div>
                ))}
              </div>
            )}
          </section>

          <section>
            <div className="page-head">
              <h2>자주 다시 만든 레시피</h2>
            </div>
            {frequentError ? (
              <ErrorState
                message={frequentError}
                onRetry={() => setFrequentReload((v) => v + 1)}
              />
            ) : frequent === null ? (
              <LoadingBlock />
            ) : frequent.length === 0 ? (
              <p className="muted">조리 기록이 쌓이면 자주 만든 레시피가 여기에 표시됩니다.</p>
            ) : (
              <div className="card-list">
                {frequent.map(({ recipe, count }) => (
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
                      <span className="badge">{count}번 만들었어요</span>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>
        </>
      )}
    </div>
  )
}
