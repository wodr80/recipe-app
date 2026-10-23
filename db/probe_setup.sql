-- 무결성 프로브용 기초 데이터
INSERT INTO users (display_name) VALUES ('probe-owner');            -- id 1
INSERT INTO recipe (owner_id, title, status) VALUES (1, '레시피A', 'DRAFT');  -- id 1
INSERT INTO recipe (owner_id, title, status) VALUES (1, '레시피B', 'DRAFT');  -- id 2
INSERT INTO recipe_version (recipe_id, version_no, category, confirmed_at) VALUES (1, 1, 'OTHER', NOW()); -- id 1 (A의 버전)
INSERT INTO recipe_version (recipe_id, version_no, category, confirmed_at) VALUES (2, 1, 'OTHER', NOW()); -- id 2 (B의 버전)
INSERT INTO cooking_log (owner_id, recipe_id, recipe_version_id, cooked_at) VALUES (1, 1, 1, NOW()); -- id 1
INSERT INTO cooking_log (owner_id, recipe_id, recipe_version_id, cooked_at) VALUES (1, 1, 1, NOW()); -- id 2
INSERT INTO analysis_snapshot (cooking_log_id, coefficient_set_version, conversion_version, formula_version, denominator_type) VALUES (1, 1, 1, 'v1', 'MAIN_100G'); -- id 1 (log1의 스냅샷)
