import { useNavigate } from 'react-router-dom'
import { useAuth } from '../lib/auth'
import { markOnboarded } from '../lib/local'

// SC-01 온보딩: 서비스 한 줄 소개 + 첫 레시피 등록 유도.
// [시작하기]와 [건너뛰기] 모두 온보딩 완료를 기록한 뒤 이동한다.
export default function Onboarding() {
  const navigate = useNavigate()
  const { me } = useAuth()
  const isLoggedIn = !!me

  const handleStart = () => {
    markOnboarded()
    navigate(isLoggedIn ? '/recipes/new' : '/login')
  }

  const handleSkip = () => {
    markOnboarded()
    navigate(isLoggedIn ? '/' : '/login')
  }

  return (
    <div className="page">
      <h1>내 입맛에 맞게, 레시피를 기록하세요</h1>
      <p>
        레시피를 저장하고 직접 만들어 본 조미료 비율을 기록하면, 기준 레시피와 비교해
        단맛·짠맛·매운맛이 얼마나 달라졌는지 보여드립니다.
      </p>
      <div className="card">
        <p className="title">첫 레시피를 등록해 보세요</p>
        <p className="muted small">
          자주 만드는 레시피 하나만 등록하면, 다음에 만들 때부터 내 방식대로 바꾼 맛의 변화를
          확인할 수 있습니다.
        </p>
      </div>
      <button type="button" className="btn primary block" onClick={handleStart}>
        시작하기
      </button>
      <button type="button" className="btn block" onClick={handleSkip}>
        건너뛰기
      </button>
    </div>
  )
}
