# 레시피 저장 앱 (recipe-app)

기획 v1.2 → 상세 설계 1단계(개정본, ERD·DDL) → 상세 설계 2단계(API·화면)를 실제 코드로 옮기는 개발 착수 패키지.

## 구성
- `db/schema.sql` — 상세 설계 1단계 DDL 원문 (MySQL 8 기준, CREATE TABLE 21 + ALTER 3) + Auth 단계에서 추가한 password_reset_token (파일 끝 주석에 사유 기록)
- `db/schema_mariadb.sql` — MariaDB 검증용 사본 (collation만 utf8mb4_0900_ai_ci → utf8mb4_unicode_ci로 치환)
- `db/probe_setup.sql` — 무결성 프로브용 기초 데이터
- `backend/` — Spring Boot 3.5.16 / Java 21 백엔드 스켈레톤 + 맛 계산 코어 + 골든 테스트 6건

## 로컬 환경 (이 VM 기준)
- JDK: `~/workspace/tools/jdk-21.0.13+9` (Temurin 21), Maven: `~/workspace/tools/apache-maven-3.9.9`
- MariaDB 10.11.14: `~/workspace/tools/mariadb-10.11.14-linux-systemd-x86_64`, 데이터 `db/data/`, 소켓 `db/mariadb.sock`, 포트 3307
- 주의: 이 VM은 JVM 발신 TLS가 막혀 있어 Maven Central에 직접 접속할 수 없다.
  의존성은 curl로 `~/workspace/tools/m2repo`에 미리 받아 두었고, 빌드는 오프라인으로 돌린다:
  `mvn -o -Dmaven.repo.local=~/workspace/tools/m2repo test`

## 인증: 이메일 + JWT (결정 6, 상세 설계 2단계 5쪽·13쪽)

- `Authorization: Bearer <accessToken>` 헤더로 인증한다 (`auth/JwtAuthenticationFilter`). 구 X-User-Id 임시 어댑터는 제거됐다.
- 액세스 토큰 30분(만료 시 `401 TOKEN_EXPIRED`), 리프레시 토큰은 SHA-256 해시만 저장하고 교체 발급한다. 무효화된 리프레시 재사용 시 `401 REFRESH_REUSED` + 해당 사용자의 토큰 전부 무효화.
- 서명 키는 환경변수 `JWT_SECRET`으로만 주입한다 (고정 기본값 없음, 32바이트 미만이면 기동 거부). 통합 테스트는 테스트 전용 키를 테스트 프로퍼티에만 둔다.
- 공개 API는 가입·로그인·재발급·비밀번호 재설정 요청/확정뿐이고 나머지는 전부 인증 필수다.
- 비밀번호 재설정 메일은 `PasswordResetMailSender` 경계 뒤에 있다. 기본(dev/test) 구현은 실제 발송 없는 스텁이고, `prod` 프로필에서만 스마트워크 SMTP(`MAIL_HOST` 등 환경변수) 구현이 활성화된다. 이 VM에서는 SMTP 실발송을 검증하지 않았다.
- My/계정: `GET/PATCH /me`, `GET /me/summary`, `POST /me/delete-request`(상태 DELETED + 토큰 전부 무효화 + 본인 데이터 소프트 삭제, 물리 삭제는 미확정이라 하지 않음), `GET /me/export`는 예약 엔드포인트로 501.

## 설계 결정 기록
- 2026-10-23 B안 확정 (주재료 중량 강제 시점): 볶음·구이(STIR_FRY_GRILL) 초안(version_no=0)은 주재료 중량 없이 저장 허용하고 확정(confirm) 시점에만 차단한다 — DDL `ck_version_ready_main`을 확정본(version_no>=1)에만 조건부로 개정했고, confirm은 중량이 없으면 상태 전이 없이 400 `MAIN_WEIGHT_REQUIRED` (details에 blockReason=MISSING_MAIN_WEIGHT_BASE)를 반환한다.

## 검증 결과 (2026-10-23)
- DDL: MariaDB 10.11.14에서 21개 테이블 생성, 오류 0건 (원본은 MySQL 8 전용 collation에서만 실패 — 방언 차이)
- 무결성 프로브 4건 전부 통과 (복합 FK 2건, UNIQUE 2건)
- 골든 테스트 GT-1~6 전부 통과 (Tests run: 6, Failures: 0, Errors: 0)
