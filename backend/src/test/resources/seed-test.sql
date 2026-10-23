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
