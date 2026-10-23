# 로컬 실행 가이드 — 내 PC에서 앱 눌러보기

백엔드·프론트·DB를 본인 PC에서 직접 띄워 화면을 확인하기 위한 패키지다.

> 검증 상태 (솔직하게)
> - 시드(`db/seed_dev.sql`)와 백엔드 실동선은 개발 VM의 MariaDB에서 실제로 검증했다
>   (가입 → 레시피 등록 → 확정 → 조리 → 분석에서 단맛 3.2 → 6.4, +100%까지 확인).
> - Docker 구성(`docker-compose.yml`, Dockerfile 2개)은 개발 VM에 Docker가 없어
>   **실행 검증은 하지 못했고** 문법·경로·환경변수 대조만 마쳤다. 문제가 생기면
>   아래 "문제 해결"을 보고, 그래도 안 되면 방법 B(수동 실행)로 우회하면 된다.

## 사전 준비

- 방법 A: **Docker Desktop** 설치 (Windows/Mac 무관)
- 방법 B: **JDK 21**, **Maven 3.9+**, **Node 24**, **MySQL 8** 설치

```bash
git clone https://github.com/wodr80/recipe-app.git
cd recipe-app
```

## 방법 A — Docker (명령 2개)

```bash
docker compose up --build
```

- 첫 실행은 백엔드 빌드 때문에 수 분 걸린다.
- 다 뜨면 브라우저에서 **http://localhost:5173** 접속.
- 종료: `Ctrl+C` 후 `docker compose down`
- 데이터를 처음부터 다시 넣고 싶으면: `docker compose down -v`
  (시드 스크립트는 빈 DB 볼륨에서만 자동 실행된다)

구성: MySQL 8(3306, DB `recipe_app`, 사용자 `recipe`) + 백엔드(8080) + 프론트(5173).
비밀번호·JWT 시크릿은 compose 파일 안의 **로컬 개발 전용 기본값**이다. 운영에 쓰지 말 것.

## 방법 B — 수동 실행

### 1) DB 만들기 + 스키마·시드 적용

```sql
CREATE DATABASE recipe_app CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'recipe'@'localhost' IDENTIFIED BY 'recipe_dev_pw';
GRANT ALL PRIVILEGES ON recipe_app.* TO 'recipe'@'localhost';
```

```bash
mysql -uroot -p --default-character-set=utf8mb4 recipe_app < db/schema.sql
mysql -urecipe -p --default-character-set=utf8mb4 recipe_app < db/seed_dev.sql
```

### 2) 백엔드 실행

```bash
cd backend
# PowerShell이면 $env:DB_HOST="localhost" 형태로, cmd면 set 으로 바꿔서 입력
export DB_HOST=localhost DB_PORT=3306 DB_NAME=recipe_app
export DB_USERNAME=recipe DB_PASSWORD=recipe_dev_pw
export JWT_SECRET=local-dev-only-jwt-secret-change-me-0123456789
mvn spring-boot:run
```

- `JWT_SECRET`은 32바이트보다 짧으면 백엔드가 기동을 거부한다. 로컬용 임의 문자열이면 된다.

### 3) 프론트 실행

```bash
cd frontend
npm install
npm run dev
```

- 브라우저에서 **http://localhost:5173** 접속 (dev 서버가 /api를 8080으로 프록시한다).

## 확인 순서 (이 순서대로 눌러보면 핵심 동선이 다 돈다)

1. **회원가입**: 아무 이메일 + 비밀번호(8자 이상, 영문·숫자·특수문자 중 2종 이상). 가입 후 로그인.
2. **레시피 직접 등록**: 제목 "제육볶음", 카테고리 볶음·구이,
   주재료 돼지고기 500g, 조미료로 **설탕 2큰술 · 간장 1큰술** 추가 후 저장.
   - 재료 검색에서 "설탕"이 깨지지 않고 나오면 시드가 제대로 들어간 것이다.
3. **확정(confirm)** 버튼으로 READY 상태로 만들기.
4. **조리 기록 작성**: 기준값이 복사돼 있다. **설탕만 2 → 4큰술**로 바꾸고 저장.
5. **분석 결과 확인**: 단맛 **3.2 → 6.4 (+100%)**, 짠맛 1.4, 변경 조미료에 설탕이 보이면 정상.
   - 참고: 고추장은 큰술→g 환산 초안값이 없어서, 큰술로 넣으면 분석에서 제외된다.
     g 단위로 입력하면 반영된다 (시드 파일 주석 참조).

## 문제 해결

| 증상 | 원인·대처 |
|---|---|
| 포트 충돌 (5173/8080/3306 already in use) | 이미 실행 중인 다른 앱/이전 실행을 종료하거나, compose의 ports 매핑 앞 숫자를 바꾼다 |
| 백엔드가 JWT 관련 오류로 기동 실패 | `JWT_SECRET` 미설정 또는 32바이트 미만. 긴 임의 문자열로 설정 |
| Docker에서 재료 검색이 비어 있음 | 시드 미적용. 초기화 스크립트는 빈 볼륨에서만 실행되니 `docker compose down -v` 후 다시 up |
| 백엔드 기동 시 스키마 validate 오류 | 스키마 적용 누락이거나 DB 버전 문제. MySQL 8인지, `db/schema.sql`을 적용했는지 확인 (MariaDB면 `db/schema_mariadb.sql` 사용) |
| 로그인은 되는데 분석 점수가 안 나옴 | 조리 기록의 주재료 중량(실제)이 비면 정규화가 중단되는 게 정상 동작이다. 중량을 넣고 다시 분석 |

## 선택 — Cloudflare 터널로 원격 확인

이미 만들어 둔 터널(`recipe-app-dev`, 주소 **https://recipe.devnest.co.kr**)의
ingress가 `localhost:5173`을 가리키고 있다. 본인 PC에서 위 방법 A 또는 B로
앱을 5173에 띄운 뒤 cloudflared를 실행하면 그 주소로 외부에서도 접속된다.

```bash
# cloudflared 설치 후 (토큰은 Cloudflare 대시보드 Zero Trust > Networks > Tunnels
# > recipe-app-dev 의 Configure 화면에서 확인)
cloudflared tunnel run --token <터널 토큰>
```

- 주의: 터널이 켜져 있는 동안은 **주소를 아는 누구나 접속할 수 있다.**
  확인이 끝나면 cloudflared를 종료할 것. 개발용 기본 비밀번호를 그대로 쓰므로
  켜 둔 채로 방치하지 말 것.
