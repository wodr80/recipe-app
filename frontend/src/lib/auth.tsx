import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { api, AUTH_EXPIRED_EVENT, clearTokens, hasTokens, setTokens } from './api'
import type { MeResponse, SignupResponse, TokenResponse } from './types'

interface AuthState {
  me: MeResponse | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  signup: (email: string, password: string, displayName: string) => Promise<SignupResponse>
  logout: () => Promise<void>
  refreshMe: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<MeResponse | null>(null)
  const [loading, setLoading] = useState<boolean>(hasTokens())

  const refreshMe = useCallback(async () => {
    if (!hasTokens()) {
      setMe(null)
      setLoading(false)
      return
    }
    try {
      const res = await api.get<MeResponse>('/me')
      setMe(res)
    } catch {
      setMe(null)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refreshMe()
  }, [refreshMe])

  // 리프레시까지 실패한 강제 만료 시 로컬 상태를 비운다.
  useEffect(() => {
    const handler = () => setMe(null)
    window.addEventListener(AUTH_EXPIRED_EVENT, handler)
    return () => window.removeEventListener(AUTH_EXPIRED_EVENT, handler)
  }, [])

  const login = useCallback(
    async (email: string, password: string) => {
      const tokens = await api.postPublic<TokenResponse>('/auth/login', { email, password })
      setTokens(tokens.accessToken, tokens.refreshToken)
      const res = await api.get<MeResponse>('/me')
      setMe(res)
    },
    [],
  )

  const signup = useCallback(async (email: string, password: string, displayName: string) => {
    return api.postPublic<SignupResponse>('/auth/signup', { email, password, displayName })
  }, [])

  const logout = useCallback(async () => {
    const refreshToken = localStorage.getItem('recipe.refreshToken')
    try {
      if (refreshToken) {
        await api.post('/auth/logout', { refreshToken })
      }
    } catch {
      // 서버 로그아웃이 실패해도 로컬 토큰은 비운다.
    } finally {
      clearTokens()
      setMe(null)
    }
  }, [])

  const value = useMemo(
    () => ({ me, loading, login, signup, logout, refreshMe }),
    [me, loading, login, signup, logout, refreshMe],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const { me, loading } = useAuth()
  const location = useLocation()
  if (loading) {
    return <div className="page"><p className="muted">불러오는 중…</p></div>
  }
  if (!me) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  return <>{children}</>
}
