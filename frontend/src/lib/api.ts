// API 클라이언트 (베이스 /api/v1).
// - 액세스 토큰은 localStorage에 보관하고 Authorization: Bearer로 붙인다.
// - 401이 오면 리프레시 토큰으로 1회 교체 발급을 시도하고 원래 요청을 재시도한다.
//   교체도 실패하면 토큰을 비우고 'auth:expired' 이벤트를 올려서 앱이 로그아웃 처리하게 한다.
// - 오류는 백엔드 공통 포맷 {code, message, details}를 ApiError로 변환한다.

import type { TokenResponse } from './types'

const BASE = '/api/v1'
const ACCESS_KEY = 'recipe.accessToken'
const REFRESH_KEY = 'recipe.refreshToken'

export class ApiError extends Error {
  code: string
  status: number
  details: Record<string, unknown> | null

  constructor(status: number, code: string, message: string, details: Record<string, unknown> | null) {
    super(message)
    this.status = status
    this.code = code
    this.details = details
  }
}

export function getAccessToken(): string | null {
  return localStorage.getItem(ACCESS_KEY)
}

export function getRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_KEY)
}

export function setTokens(accessToken: string, refreshToken: string): void {
  localStorage.setItem(ACCESS_KEY, accessToken)
  localStorage.setItem(REFRESH_KEY, refreshToken)
}

export function clearTokens(): void {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
}

export function hasTokens(): boolean {
  return !!getAccessToken() && !!getRefreshToken()
}

export const AUTH_EXPIRED_EVENT = 'auth:expired'

let refreshInFlight: Promise<boolean> | null = null

async function tryRefresh(): Promise<boolean> {
  if (refreshInFlight) return refreshInFlight
  refreshInFlight = (async () => {
    const refreshToken = getRefreshToken()
    if (!refreshToken) return false
    try {
      const res = await fetch(`${BASE}/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      })
      if (!res.ok) return false
      const tokens = (await res.json()) as TokenResponse
      setTokens(tokens.accessToken, tokens.refreshToken)
      return true
    } catch {
      return false
    } finally {
      refreshInFlight = null
    }
  })()
  return refreshInFlight
}

interface RequestOptions {
  method?: string
  body?: unknown
  headers?: Record<string, string>
  /** 401 시 리프레시 재시도를 하지 않는다 (로그인 등 인증 엔드포인트용). */
  skipRefresh?: boolean
}

async function request<T>(path: string, opts: RequestOptions = {}, retried = false): Promise<T> {
  const headers: Record<string, string> = { ...(opts.headers ?? {}) }
  if (opts.body !== undefined) headers['Content-Type'] = 'application/json'
  const accessToken = getAccessToken()
  if (accessToken) headers['Authorization'] = `Bearer ${accessToken}`

  let res: Response
  try {
    res = await fetch(`${BASE}${path}`, {
      method: opts.method ?? 'GET',
      headers,
      body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', '네트워크 연결을 확인해 주세요.', null)
  }

  if (res.status === 401 && !retried && !opts.skipRefresh && !path.startsWith('/auth/')) {
    const refreshed = await tryRefresh()
    if (refreshed) {
      return request<T>(path, opts, true)
    }
    clearTokens()
    window.dispatchEvent(new Event(AUTH_EXPIRED_EVENT))
    throw new ApiError(401, 'UNAUTHORIZED', '로그인이 만료되었습니다. 다시 로그인해 주세요.', null)
  }

  if (res.status === 204) {
    return undefined as T
  }

  const text = await res.text()
  let parsed: unknown = null
  if (text) {
    try {
      parsed = JSON.parse(text)
    } catch {
      parsed = null
    }
  }

  if (!res.ok) {
    const err = (parsed ?? {}) as { code?: string; message?: string; details?: Record<string, unknown> | null }
    throw new ApiError(
      res.status,
      err.code ?? 'UNKNOWN',
      err.message ?? `요청이 실패했습니다 (${res.status})`,
      err.details ?? null,
    )
  }

  return parsed as T
}

export const api = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, body?: unknown, headers?: Record<string, string>) =>
    request<T>(path, { method: 'POST', body, headers }),
  patch: <T>(path: string, body?: unknown) => request<T>(path, { method: 'PATCH', body }),
  put: <T>(path: string, body?: unknown) => request<T>(path, { method: 'PUT', body }),
  del: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
  /** 인증 엔드포인트 전용: 401이어도 리프레시를 시도하지 않는다. */
  postPublic: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: 'POST', body, skipRefresh: true }),
}

export function newIdempotencyKey(): string {
  return crypto.randomUUID()
}
