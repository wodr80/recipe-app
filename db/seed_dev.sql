-- 개발용 시드 (recipe_app_local / 로컬 Docker 등 개발 DB 전용)
--
-- 목적: 로컬 실행 패키지(LOCAL_RUN.md)에서 화면을 눌러보기 위한 최소 마스터 데이터.
-- 사용자(users) 행은 넣지 않는다 — 앱에서 회원가입으로 직접 만든다.
--
-- 수치 출처 (새로 지어낸 값 없음):
--   - 맛 계수(1큰술 기준): 기획서 v1.0 초안 계수표 / v1.2 부록 표
--       설탕 단맛 8, 소금 짠맛 10, 미림 단맛 3, 간장 짠맛 7·감칠맛 5,
--       고추장 단맛 5·짠맛 3·매운맛 4, 고춧가루 매운맛 7, 식초 신맛 9
--   - 단위 환산(1큰술->g): 기획서 v1.2 단위 환산표 (초안)
--       설탕 12g, 소금 18g, 간장 15g, 미림 15g, 식초 15g, 고춧가루 약 7-8g
--   - 작은술(TSP) 환산은 통합 테스트 시드(seed-test.sql)의 규칙대로 큰술 값 / 3.
--   - 별칭·대체재 구성은 통합 테스트 시드와 동일 (실파->대파, 천일염->소금, 설탕->꿀).
--
-- 주의: 계수·환산은 전부 "초안값"이다. 사전 검증(실계량·방향 일치율 실험)에서
--       확정하기 전까지 운영 확정값이 아니다.
-- 예외 메모:
--   - 고춧가루 큰술 환산은 초안표가 "약 7-8g" 범위 표기라 중간값 7.5g을 대표값으로 썼다.
--   - 고추장 큰술 환산값은 초안표에 없어 넣지 않았다. 고추장은 g 단위로 입력해야
--     분석에 반영된다 (환산 행이 없으면 해당 재료는 분석에서 제외된다).
--   - 간장 큰술 환산은 v1.2 초안표의 15g을 쓴다. 통합 테스트 시드의 17g·짠맛 계수 10은
--     테스트 전용 픽스처 값이라 여기서는 쓰지 않는다.

-- 이 파일은 docker-entrypoint-initdb.d 등에서 mysql 클라이언트로 실행된다. 클라이언트 접속 문자셋이
-- latin1이면 한글 리터럴이 이중 인코딩되어 저장되고(돼지고기 -> 12자), JDBC(UTF-8) 검색이 매칭되지 않는다.
-- 어떤 클라이언트로 실행하든 UTF-8로 해석되도록 세션 문자셋을 고정한다.
SET NAMES utf8mb4;

INSERT INTO ingredient_master (id, name, category, is_seasoning, is_liquid, density_g_per_ml) VALUES
  (1, '돼지고기', 'GENERAL', 0, 0, NULL),
  (2, '설탕', 'GENERAL', 1, 0, NULL),
  (3, '간장', 'GENERAL', 1, 1, NULL),
  (4, '대파', 'GENERAL', 0, 0, NULL),
  (5, '소금', 'GENERAL', 1, 0, NULL),
  (6, '꿀', 'GENERAL', 1, 1, NULL),
  (7, '미림', 'GENERAL', 1, 1, NULL),
  (8, '고추장', 'GENERAL', 1, 0, NULL),
  (9, '고춧가루', 'GENERAL', 1, 0, NULL),
  (10, '식초', 'GENERAL', 1, 1, NULL);

INSERT INTO ingredient_alias (ingredient_id, alias) VALUES
  (4, '실파'),
  (5, '천일염');

INSERT INTO ingredient_substitute (ingredient_id, substitute_ingredient_id, note) VALUES
  (2, 6, '단맛 대체');

INSERT INTO unit_conversion (ingredient_id, from_unit, grams_per_unit, conversion_version) VALUES
  (2, 'TBSP', 12.0000, 1),
  (2, 'TSP', 4.0000, 1),
  (3, 'TBSP', 15.0000, 1),
  (3, 'TSP', 5.0000, 1),
  (5, 'TBSP', 18.0000, 1),
  (5, 'TSP', 6.0000, 1),
  (7, 'TBSP', 15.0000, 1),
  (7, 'TSP', 5.0000, 1),
  (9, 'TBSP', 7.5000, 1),
  (9, 'TSP', 2.5000, 1),
  (10, 'TBSP', 15.0000, 1),
  (10, 'TSP', 5.0000, 1);

INSERT INTO taste_coefficient_set (id, version_no, status, description) VALUES
  (1, 1, 'ACTIVE', '개발용 계수 세트 (기획 초안값, 사전 검증 전)');

INSERT INTO taste_coefficient_item (set_id, ingredient_id, taste, coefficient_per_tbsp) VALUES
  (1, 2, 'SWEET', 8.0000),
  (1, 5, 'SALTY', 10.0000),
  (1, 7, 'SWEET', 3.0000),
  (1, 3, 'SALTY', 7.0000),
  (1, 3, 'UMAMI', 5.0000),
  (1, 8, 'SWEET', 5.0000),
  (1, 8, 'SALTY', 3.0000),
  (1, 8, 'SPICY', 4.0000),
  (1, 9, 'SPICY', 7.0000),
  (1, 10, 'SOUR', 9.0000);
