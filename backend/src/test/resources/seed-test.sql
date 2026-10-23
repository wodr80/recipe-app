-- 통합 테스트 시드 (recipe_app_test 전용)
-- 테스트 코드(RecipeApiIntegrationTest)와 id를 일치시킨다:
--   users: 1=소유자, 2=타인
--   ingredient_master: 1=돼지고기(is_seasoning=0), 2=설탕(is_seasoning=1), 3=간장(is_seasoning=1)
--   unit_conversion: conversion_version=1, 설탕 TBSP=12g, 간장 TBSP=17g
INSERT INTO users (id, display_name, status) VALUES
  (1, '테스트 소유자', 'ACTIVE'),
  (2, '테스트 타인', 'ACTIVE');

-- JWT 인증 통합 테스트용 로그인 수단 (Auth 단계에서 추가).
-- 비밀번호는 테스트 코드의 픽스처 상수와 짝을 이루는 테스트 전용 값이며 운영 비밀이 아니다.
-- 해시는 BCrypt이며 원문은 테스트 헬퍼(TestAuth)에만 있다.
INSERT INTO user_identity (user_id, provider, provider_subject, password_hash) VALUES
  (1, 'LOCAL', 'owner@test.local', '$2a$10$Xgt3SM4RkvCuAVTyx0.0aewVkLg/Qtvw5wykpiOj8N6m14qysMQ0a'),
  (2, 'LOCAL', 'other@test.local', '$2a$10$KylY6ZgqZjE8Jhpw0D5co.MZIimyTdRV91Q9dK9vlLDmc94DT5H9G');

INSERT INTO ingredient_master (id, name, category, is_seasoning, is_liquid, density_g_per_ml) VALUES
  (1, '돼지고기', 'GENERAL', 0, 0, NULL),
  (2, '설탕', 'GENERAL', 1, 0, NULL),
  (3, '간장', 'GENERAL', 1, 1, NULL),
  (4, '대파', 'GENERAL', 0, 0, NULL),
  (5, '소금', 'GENERAL', 1, 0, NULL),
  (6, '꿀', 'GENERAL', 1, 1, NULL);

-- Ingredient 도메인 테스트용 별칭·대체재 (이름에 별칭 문자열이 포함되지 않는 조합으로 골랐다):
--   '실파'는 대파의 이름에 없고, '천일염'은 소금의 이름에 없어 별칭 전용 매칭을 검증할 수 있다.
INSERT INTO ingredient_alias (ingredient_id, alias) VALUES
  (4, '실파'),
  (5, '천일염');

INSERT INTO ingredient_substitute (ingredient_id, substitute_ingredient_id, note) VALUES
  (2, 6, '단맛 대체');

INSERT INTO unit_conversion (ingredient_id, from_unit, grams_per_unit, conversion_version) VALUES
  (2, 'TBSP', 12.0000, 1),
  (3, 'TBSP', 17.0000, 1),
  (2, 'TSP', 4.0000, 1),
  (3, 'TSP', 5.6667, 1),
  (5, 'TBSP', 18.0000, 1);

-- 맛 계수 ACTIVE 세트 (version 1): 설탕 SWEET 8.0/큰술은 골든 테스트와 같은 값.
-- 간장 SALTY 10.0/큰술은 CookingLog 통합 테스트 전용 값이다 (설계 문서 확정값 아님).
INSERT INTO taste_coefficient_set (id, version_no, status, description) VALUES
  (1, 1, 'ACTIVE', '통합 테스트용 계수 세트');

INSERT INTO taste_coefficient_item (set_id, ingredient_id, taste, coefficient_per_tbsp) VALUES
  (1, 2, 'SWEET', 8.0000),
  (1, 3, 'SALTY', 10.0000);
