-- 통합 테스트 시드 (recipe_app_test 전용)
-- 테스트 코드(RecipeApiIntegrationTest)와 id를 일치시킨다:
--   users: 1=소유자, 2=타인
--   ingredient_master: 1=돼지고기(is_seasoning=0), 2=설탕(is_seasoning=1), 3=간장(is_seasoning=1)
--   unit_conversion: conversion_version=1, 설탕 TBSP=12g, 간장 TBSP=17g
INSERT INTO users (id, display_name, status) VALUES
  (1, '테스트 소유자', 'ACTIVE'),
  (2, '테스트 타인', 'ACTIVE');

INSERT INTO ingredient_master (id, name, category, is_seasoning, is_liquid, density_g_per_ml) VALUES
  (1, '돼지고기', 'GENERAL', 0, 0, NULL),
  (2, '설탕', 'GENERAL', 1, 0, NULL),
  (3, '간장', 'GENERAL', 1, 1, NULL);

INSERT INTO unit_conversion (ingredient_id, from_unit, grams_per_unit, conversion_version) VALUES
  (2, 'TBSP', 12.0000, 1),
  (3, 'TBSP', 17.0000, 1),
  (2, 'TSP', 4.0000, 1),
  (3, 'TSP', 5.6667, 1);

-- 맛 계수 ACTIVE 세트 (version 1): 설탕 SWEET 8.0/큰술은 골든 테스트와 같은 값.
-- 간장 SALTY 10.0/큰술은 CookingLog 통합 테스트 전용 값이다 (설계 문서 확정값 아님).
INSERT INTO taste_coefficient_set (id, version_no, status, description) VALUES
  (1, 1, 'ACTIVE', '통합 테스트용 계수 세트');

INSERT INTO taste_coefficient_item (set_id, ingredient_id, taste, coefficient_per_tbsp) VALUES
  (1, 2, 'SWEET', 8.0000),
  (1, 3, 'SALTY', 10.0000);
