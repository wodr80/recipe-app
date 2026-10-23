# 레시피 저장 앱 프론트엔드

React + Vite + TypeScript. 화면 18개(SC-01~18, 상세 설계 2단계 기준)를 3탭(홈·저장함·마이) 셸으로 구현했다.

## 실행

```bash
npm install
npm run dev    # http://localhost:5173 — /api는 localhost:8080 백엔드로 프록시된다
npm run build  # 타입체크 + 프로덕션 빌드 (dist/)
```

백엔드가 먼저 떠 있어야 데이터가 보인다. API 베이스는 `/api/v1`이며 코드에서는 상대 경로만 쓴다.

## 구조

- `src/lib/api.ts` — API 클라이언트. 액세스 토큰 보관, 401 시 리프레시 1회 교체 후 재요청, 실패 시 강제 로그아웃 이벤트.
- `src/lib/auth.tsx` — 인증 상태(AuthProvider/useAuth)와 RequireAuth 가드.
- `src/lib/types.ts` — 백엔드 DTO와 1:1로 맞춘 타입.
- `src/lib/labels.ts` / `format.ts` — 코드값→한국어 문구, 표시 포맷 규칙.
  - TasteAnalysis 응답의 표시값은 서버가 반올림한 그대로 쓰고, CookingLog 요약의 원값만 클라이언트에서 소수 1자리로 포맷한다.
- `src/lib/local.ts` — 조리 입력 임시 자동저장(로컬), 요리 모드 세션, 온보딩 플래그. 서버로 보내지 않는다.
- `src/pages/` — 화면별 페이지. `src/components/` — 앱 셸, 공통 상태(로딩/빈 상태/에러/차단), 재료 자동완성, 레시피 폼, 분석 뷰.

## 비고

- SC-09(붙여넣기 보정)의 초안 저장은 `PUT /recipes/{id}/draft`(초안 버전 upsert)를 쓴다.
- 조리 입력(SC-11) 제출 시 DRAFT 레시피는 `POST /recipes/{id}/confirm-and-cook`로 확정과 기록 생성을 함께 처리한다.
