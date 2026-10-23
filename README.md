# 레시피 저장 앱 (recipe-app)

기획 v1.2 → 상세 설계 1단계(개정본, ERD·DDL) → 상세 설계 2단계(API·화면)를 실제 코드로 옮기는 개발 착수 패키지.

## 구성
- `db/schema.sql` — 상세 설계 1단계 DDL 원문 (MySQL 8 기준, CREATE TABLE 21 + ALTER 3)
- `db/schema_mariadb.sql` — MariaDB 검증용 사본 (collation만 utf8mb4_0900_ai_ci → utf8mb4_unicode_ci로 치환)
- `db/probe_setup.sql` — 무결성 프로브용 기초 데이터
- `backend/` — Spring Boot 3.5.16 / Java 21 백엔드 스켈레톤 + 맛 계산 코어 + 골든 테스트 6건

## 로컬 환경 (이 VM 기준)
- JDK: `~/workspace/tools/jdk-21.0.13+9` (Temurin 21), Maven: `~/workspace/tools/apache-maven-3.9.9`
- MariaDB 10.11.14: `~/workspace/tools/mariadb-10.11.14-linux-systemd-x86_64`, 데이터 `db/data/`, 소켓 `db/mariadb.sock`, 포트 3307
- 주의: 이 VM은 JVM 발신 TLS가 막혀 있어 Maven Central에 직접 접속할 수 없다.
  의존성은 curl로 `~/workspace/tools/m2repo`에 미리 받아 두었고, 빌드는 오프라인으로 돌린다:
  `mvn -o -Dmaven.repo.local=~/workspace/tools/m2repo test`

## 임시 인증: X-User-Id 헤더 (JWT 구현 시 교체)

JWT 인증(결정 6)이 아직 구현되지 않아, Recipe API는 임시 인증 어댑터로 동작한다.

- 요청 헤더 `X-User-Id: <users.id 숫자>`를 보내면 그 사용자로 인증된 것으로 취급한다 (`auth/XUserIdAuthFilter`).
- 헤더가 없거나 숫자가 아니면 인증 없음으로 취급해 `401 UNAUTHORIZED`(ErrorResponse JSON)를 반환한다.
- 서비스 계층은 `auth/CurrentUserProvider`로만 현재 사용자 id를 가져간다. JWT 구현 시 필터와 이 구현체만 교체하면 된다.

## 설계 결정 기록
- 2026-10-23 B안 확정 (주재료 중량 강제 시점): 볶음·구이(STIR_FRY_GRILL) 초안(version_no=0)은 주재료 중량 없이 저장 허용하고 확정(confirm) 시점에만 차단한다 — DDL `ck_version_ready_main`을 확정본(version_no>=1)에만 조건부로 개정했고, confirm은 중량이 없으면 상태 전이 없이 400 `MAIN_WEIGHT_REQUIRED` (details에 blockReason=MISSING_MAIN_WEIGHT_BASE)를 반환한다.

## 검증 결과 (2026-10-23)
- DDL: MariaDB 10.11.14에서 21개 테이블 생성, 오류 0건 (원본은 MySQL 8 전용 collation에서만 실패 — 방언 차이)
- 무결성 프로브 4건 전부 통과 (복합 FK 2건, UNIQUE 2건)
- 골든 테스트 GT-1~6 전부 통과 (Tests run: 6, Failures: 0, Errors: 0)
