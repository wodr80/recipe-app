import type { ReactNode } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import AppShell from './components/AppShell'
import { AuthProvider, RequireAuth } from './lib/auth'
import { hasTokens } from './lib/api'
import { isOnboarded } from './lib/local'
import Onboarding from './pages/Onboarding'
import Login from './pages/Login'
import Signup from './pages/Signup'
import PasswordReset from './pages/PasswordReset'
import Home from './pages/Home'
import Library from './pages/Library'
import RecipeDetail from './pages/RecipeDetail'
import RecipeNew from './pages/RecipeNew'
import RecipeUrlNew from './pages/RecipeUrlNew'
import RecipeStructure from './pages/RecipeStructure'
import RecipeVersions from './pages/RecipeVersions'
import Cook from './pages/Cook'
import CookMode from './pages/CookMode'
import Analysis from './pages/Analysis'
import Evaluate from './pages/Evaluate'
import LogDetail from './pages/LogDetail'
import My from './pages/My'
import MyLogs from './pages/MyLogs'
import Settings from './pages/Settings'

// SC-01: 첫 실행 1회만 온보딩을 거친다 (로컬 플래그). 로그인 토큰이 있으면 건너뛴다.
function OnboardingGate({ children }: { children: ReactNode }) {
  if (!isOnboarded() && !hasTokens()) {
    return <Navigate to="/onboarding" replace />
  }
  return <>{children}</>
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AppShell>
          <Routes>
            <Route path="/onboarding" element={<Onboarding />} />
            <Route path="/login" element={<Login />} />
            <Route path="/signup" element={<Signup />} />
            <Route path="/reset-password" element={<PasswordReset />} />

            <Route
              path="/"
              element={
                <OnboardingGate>
                  <RequireAuth>
                    <Home />
                  </RequireAuth>
                </OnboardingGate>
              }
            />
            <Route path="/library" element={<RequireAuth><Library /></RequireAuth>} />
            <Route path="/recipes/new" element={<RequireAuth><RecipeNew /></RequireAuth>} />
            <Route path="/recipes/url-new" element={<RequireAuth><RecipeUrlNew /></RequireAuth>} />
            <Route path="/recipes/:id" element={<RequireAuth><RecipeDetail /></RequireAuth>} />
            <Route path="/recipes/:id/structure" element={<RequireAuth><RecipeStructure /></RequireAuth>} />
            <Route path="/recipes/:id/versions" element={<RequireAuth><RecipeVersions /></RequireAuth>} />
            <Route path="/recipes/:id/cook" element={<RequireAuth><Cook /></RequireAuth>} />
            <Route path="/recipes/:id/cook-mode" element={<RequireAuth><CookMode /></RequireAuth>} />
            <Route path="/logs/:logId/analysis" element={<RequireAuth><Analysis /></RequireAuth>} />
            <Route path="/logs/:logId/evaluate" element={<RequireAuth><Evaluate /></RequireAuth>} />
            <Route path="/logs/:logId" element={<RequireAuth><LogDetail /></RequireAuth>} />
            <Route path="/my" element={<RequireAuth><My /></RequireAuth>} />
            <Route path="/my/logs" element={<RequireAuth><MyLogs /></RequireAuth>} />
            <Route path="/my/settings" element={<RequireAuth><Settings /></RequireAuth>} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </AppShell>
      </AuthProvider>
    </BrowserRouter>
  )
}
