import type { ReactNode } from 'react'
import { NavLink, useLocation, useNavigate } from 'react-router-dom'
import { clearCookMode, loadCookMode } from '../lib/local'

// 3탭 셸 (홈·저장함·마이). 조리 흐름(조리 입력·요리 모드·분석·평가)에서는 탭 바를 숨긴다.
const TAB_HIDDEN_SUFFIXES = ['/cook', '/cook-mode', '/analysis', '/evaluate']

function isTabHidden(pathname: string): boolean {
  return TAB_HIDDEN_SUFFIXES.some((s) => pathname.endsWith(s))
}

export default function AppShell({ children }: { children: ReactNode }) {
  const location = useLocation()
  const navigate = useNavigate()
  const hideTabs = isTabHidden(location.pathname)
  const cookMode = loadCookMode()
  const onHome = location.pathname === '/'
  const onDetail = location.pathname.startsWith('/recipes/')
  const showResume =
    cookMode && (onHome || onDetail) && !location.pathname.endsWith('/cook-mode')

  return (
    <div className="app-shell">
      {showResume && cookMode && (
        <div className="resume-banner" role="note">
          <span>조리 중이던 레시피: {cookMode.recipeTitle}</span>
          <span className="resume-actions">
            <button
              type="button"
              className="btn small primary"
              onClick={() => navigate(`/recipes/${cookMode.recipeId}/cook-mode`)}
            >
              이어가기
            </button>
            <button
              type="button"
              className="btn small"
              onClick={() => {
                clearCookMode()
                navigate(location.pathname, { replace: true })
              }}
            >
              끝내기
            </button>
          </span>
        </div>
      )}
      <main className={hideTabs ? 'content no-tabs' : 'content'}>{children}</main>
      {!hideTabs && (
        <nav className="tab-bar" aria-label="주요 메뉴">
          <NavLink to="/" end className={({ isActive }) => (isActive ? 'tab active' : 'tab')}>
            홈
          </NavLink>
          <NavLink to="/library" className={({ isActive }) => (isActive ? 'tab active' : 'tab')}>
            저장함
          </NavLink>
          <NavLink to="/my" className={({ isActive }) => (isActive ? 'tab active' : 'tab')}>
            마이
          </NavLink>
        </nav>
      )}
    </div>
  )
}
