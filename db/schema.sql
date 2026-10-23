-- recipe-app schema.sql
-- 출처: 상세 설계 1단계 (recipe-app-detailed-design-1, 24쪽 개정본) DDL 전문
-- 구성: CREATE TABLE 22개 (본문 19 + 부록 cooking_log_evaluation, analysis_feedback
--       + Auth 구현 시 추가한 password_reset_token — 아래 파일 끝 주석 참조)
--       + 복합 FK용 ALTER TABLE 3건
-- 대상: MySQL 8 / MariaDB 10.6+ 호환 초안

CREATE TABLE users (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  display_name VARCHAR(100) NOT NULL,
  status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  deleted_at   DATETIME(6) NULL,
  created_at   DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at   DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
               ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  CONSTRAINT ck_users_status
    CHECK (status IN ('ACTIVE','DISABLED','DELETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE user_identity (
  id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id         BIGINT UNSIGNED NOT NULL,
  provider        VARCHAR(20) NOT NULL,
  provider_subject VARCHAR(255) NOT NULL,
  password_hash   VARCHAR(100) NULL,
  created_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at      DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
                  ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_identity_provider_subject
    (provider, provider_subject),
  KEY idx_identity_user (user_id),
  CONSTRAINT fk_identity_user FOREIGN KEY (user_id)
    REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT ck_identity_provider
    CHECK (provider IN ('LOCAL','KAKAO','GOOGLE','APPLE')),
  CONSTRAINT ck_identity_local_pw CHECK (
    (provider = 'LOCAL' AND password_hash IS NOT NULL)
    OR (provider <> 'LOCAL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE refresh_token (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id       BIGINT UNSIGNED NOT NULL,
  token_hash    CHAR(64) NOT NULL,
  expires_at    DATETIME(6) NOT NULL,
  revoked_at    DATETIME(6) NULL,
  replaced_by_id BIGINT UNSIGNED NULL,
  created_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_refresh_hash (token_hash),
  KEY idx_refresh_user (user_id),
  CONSTRAINT fk_refresh_user FOREIGN KEY (user_id)
    REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_refresh_replaced FOREIGN KEY (replaced_by_id)
    REFERENCES refresh_token (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE recipe (
  id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  owner_id           BIGINT UNSIGNED NOT NULL,
  title              VARCHAR(200) NOT NULL,
  source_type        VARCHAR(20) NOT NULL DEFAULT 'DIRECT',
  source_url         VARCHAR(2048) NULL,
  visibility         VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
  status             VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  current_version_id BIGINT UNSIGNED NULL,
  current_version_no INT NOT NULL DEFAULT 0,
  lock_version       INT NOT NULL DEFAULT 0,
  deleted_at         DATETIME(6) NULL,
  created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
              ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_recipe_id_current (id, current_version_id),
  KEY idx_recipe_owner_status (owner_id, status, deleted_at),
  KEY idx_recipe_title (title),
  CONSTRAINT fk_recipe_owner FOREIGN KEY (owner_id)
    REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT ck_recipe_source
    CHECK (source_type IN ('DIRECT','SNS_URL')),
  CONSTRAINT ck_recipe_visibility
    CHECK (visibility IN ('PRIVATE','PUBLIC')),
  CONSTRAINT ck_recipe_status
    CHECK (status IN ('URL_ONLY','DRAFT','READY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE recipe_version (
  id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  recipe_id           BIGINT UNSIGNED NOT NULL,
  version_no          INT NOT NULL,
  category            VARCHAR(30) NOT NULL,
  denominator_type    VARCHAR(30) NOT NULL DEFAULT 'MAIN_100G',
  main_ingredient_id  BIGINT UNSIGNED NULL,
  main_weight_g       DECIMAL(12,2) NULL,
  serving_count       DECIMAL(6,2) NULL,
  confirmed_at        DATETIME(6) NOT NULL,
  created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_version_no (recipe_id, version_no),
  UNIQUE KEY uq_version_recipe_id (recipe_id, id),
  CONSTRAINT fk_version_recipe FOREIGN KEY (recipe_id)
    REFERENCES recipe (id) ON DELETE RESTRICT,
  CONSTRAINT ck_version_category CHECK (category IN
    ('STIR_FRY_GRILL','SOUP_STEW','RICE_NOODLE','OTHER')),
  CONSTRAINT ck_version_denominator
    CHECK (denominator_type IN ('MAIN_100G')),
  CONSTRAINT ck_version_main_weight
    CHECK (main_weight_g IS NULL OR main_weight_g >= 0),
  -- B안 (2026-10-23 사용자 확정): 초안(version_no=0)은 주재료 중량 없이 저장 허용,
  -- 확정본(version_no>=1)에만 중량을 강제한다. 확정 판정은 version_no로 한다
  -- (confirmed_at은 초안 생성 시점에도 채워지는 NOT NULL 컬럼이라 판정에 쓸 수 없다).
  CONSTRAINT ck_version_ready_main CHECK (
    version_no = 0
    OR category NOT IN ('STIR_FRY_GRILL')
    OR main_weight_g IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;
ALTER TABLE recipe ADD CONSTRAINT fk_recipe_current_version
  FOREIGN KEY (id, current_version_id)
  REFERENCES recipe_version (recipe_id, id)
  ON DELETE RESTRICT;

CREATE TABLE ingredient_master (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name             VARCHAR(100) NOT NULL,
  category         VARCHAR(30) NOT NULL DEFAULT 'GENERAL',
  is_seasoning     TINYINT(1) NOT NULL DEFAULT 0,
  is_liquid        TINYINT(1) NOT NULL DEFAULT 0,
  density_g_per_ml DECIMAL(10,4) NULL,
  created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
              ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_ingredient_name (name),
  CONSTRAINT ck_ingredient_density
    CHECK (density_g_per_ml IS NULL OR density_g_per_ml > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE recipe_version ADD CONSTRAINT
  fk_version_main_ingredient FOREIGN KEY (main_ingredient_id)
  REFERENCES ingredient_master (id) ON DELETE RESTRICT;

CREATE TABLE ingredient_alias (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  ingredient_id BIGINT UNSIGNED NOT NULL,
  alias         VARCHAR(100) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_alias (alias),
  CONSTRAINT fk_alias_ingredient FOREIGN KEY (ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ingredient_substitute (
  id                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  ingredient_id         BIGINT UNSIGNED NOT NULL,
  substitute_ingredient_id BIGINT UNSIGNED NOT NULL,
  note                  VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_substitute_pair
    (ingredient_id, substitute_ingredient_id),
  CONSTRAINT fk_sub_from FOREIGN KEY (ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT,
  CONSTRAINT fk_sub_to FOREIGN KEY (substitute_ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT,
  CONSTRAINT ck_sub_not_self
    CHECK (ingredient_id <> substitute_ingredient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE unit_conversion (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  ingredient_id     BIGINT UNSIGNED NOT NULL,
  from_unit         VARCHAR(20) NOT NULL,
  grams_per_unit    DECIMAL(12,4) NOT NULL,
  conversion_version INT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_conversion
    (ingredient_id, from_unit, conversion_version),
  KEY idx_conversion_version (conversion_version),
  CONSTRAINT fk_conversion_ingredient FOREIGN KEY (ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT,
  CONSTRAINT ck_conversion_grams CHECK (grams_per_unit > 0),
  CONSTRAINT ck_conversion_unit CHECK (from_unit IN
    ('TBSP','TSP','G','KG','ML','L','PIECE','CUP','PINCH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE taste_coefficient_set (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  version_no  INT NOT NULL,
  status      VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  description VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_taste_set_version (version_no),
  CONSTRAINT ck_taste_set_status
    CHECK (status IN ('DRAFT','ACTIVE','RETIRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE taste_coefficient_item (
  id                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  set_id               BIGINT UNSIGNED NOT NULL,
  ingredient_id        BIGINT UNSIGNED NOT NULL,
  taste                VARCHAR(20) NOT NULL,
  coefficient_per_tbsp DECIMAL(12,4) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_taste_item (set_id, ingredient_id, taste),
  CONSTRAINT fk_taste_item_set FOREIGN KEY (set_id)
    REFERENCES taste_coefficient_set (id) ON DELETE RESTRICT,
  CONSTRAINT fk_taste_item_ingredient FOREIGN KEY (ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT,
  CONSTRAINT ck_taste_item_taste CHECK (taste IN
    ('SWEET','SALTY','SOUR','SPICY','UMAMI','BITTER')),
  CONSTRAINT ck_taste_item_coef CHECK (coefficient_per_tbsp >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE recipe_ingredient (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  recipe_version_id BIGINT UNSIGNED NOT NULL,
  ingredient_id     BIGINT UNSIGNED NOT NULL,
  quantity          DECIMAL(12,3) NOT NULL,
  unit              VARCHAR(20) NOT NULL,
  original_text     VARCHAR(100) NULL,
  is_main           TINYINT(1) NOT NULL DEFAULT 0,
  sort_order        INT NOT NULL DEFAULT 0,
  standard_g        DECIMAL(14,4) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_ri_version (recipe_version_id),
  KEY idx_ri_ingredient (ingredient_id),
  CONSTRAINT fk_ri_version FOREIGN KEY (recipe_version_id)
    REFERENCES recipe_version (id) ON DELETE RESTRICT,
  CONSTRAINT fk_ri_ingredient FOREIGN KEY (ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT,
  CONSTRAINT ck_ri_quantity CHECK (quantity >= 0),
  CONSTRAINT ck_ri_unit CHECK (unit IN
    ('TBSP','TSP','G','KG','ML','L','PIECE','CUP','PINCH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE recipe_step (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  recipe_version_id BIGINT UNSIGNED NOT NULL,
  step_no           INT NOT NULL,
  content           TEXT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_step_no (recipe_version_id, step_no),
  CONSTRAINT fk_step_version FOREIGN KEY (recipe_version_id)
    REFERENCES recipe_version (id) ON DELETE RESTRICT,
  CONSTRAINT ck_step_no CHECK (step_no >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tag (
  id   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_tag_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE recipe_tag (
  recipe_id BIGINT UNSIGNED NOT NULL,
  tag_id    BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (recipe_id, tag_id),
  CONSTRAINT fk_rt_recipe FOREIGN KEY (recipe_id)
    REFERENCES recipe (id) ON DELETE RESTRICT,
  CONSTRAINT fk_rt_tag FOREIGN KEY (tag_id)
    REFERENCES tag (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cooking_log (
  id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  owner_id            BIGINT UNSIGNED NOT NULL,
  recipe_id           BIGINT UNSIGNED NOT NULL,
  recipe_version_id   BIGINT UNSIGNED NOT NULL,
  cooked_at           DATETIME(6) NOT NULL,
  main_weight_g_actual DECIMAL(12,2) NULL,
  memo                VARCHAR(1000) NULL,
  latest_snapshot_id  BIGINT UNSIGNED NULL,
  idempotency_key     VARCHAR(64) NULL,
  request_hash        CHAR(64) NULL,
  lock_version        INT NOT NULL DEFAULT 0,
  deleted_at          DATETIME(6) NULL,
  created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
              ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_log_id_recipe (id, recipe_id),
  UNIQUE KEY uq_log_owner_idempotency (owner_id, idempotency_key),
  KEY idx_log_owner_date (owner_id, cooked_at, deleted_at),
  KEY idx_log_recipe (recipe_id),
  CONSTRAINT fk_log_owner FOREIGN KEY (owner_id)
    REFERENCES users (id) ON DELETE RESTRICT,
  CONSTRAINT fk_log_version FOREIGN KEY
    (recipe_id, recipe_version_id)
    REFERENCES recipe_version (recipe_id, id)
    ON DELETE RESTRICT,
  CONSTRAINT ck_log_main_weight
    CHECK (main_weight_g_actual IS NULL
           OR main_weight_g_actual >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cooking_log_ingredient (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  cooking_log_id BIGINT UNSIGNED NOT NULL,
  ingredient_id BIGINT UNSIGNED NOT NULL,
  quantity      DECIMAL(12,3) NOT NULL,
  unit          VARCHAR(20) NOT NULL,
  standard_g    DECIMAL(14,4) NULL,
  sort_order    INT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_cli_log (cooking_log_id),
  CONSTRAINT fk_cli_log FOREIGN KEY (cooking_log_id)
    REFERENCES cooking_log (id) ON DELETE RESTRICT,
  CONSTRAINT fk_cli_ingredient FOREIGN KEY (ingredient_id)
    REFERENCES ingredient_master (id) ON DELETE RESTRICT,
  CONSTRAINT ck_cli_quantity CHECK (quantity >= 0),
  CONSTRAINT ck_cli_unit CHECK (unit IN
    ('TBSP','TSP','G','KG','ML','L','PIECE','CUP','PINCH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_snapshot (
  id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  cooking_log_id          BIGINT UNSIGNED NOT NULL,
  coefficient_set_version INT NOT NULL,
  conversion_version      INT NOT NULL,
  formula_version         VARCHAR(20) NOT NULL,
  denominator_type        VARCHAR(30) NOT NULL,
  denominator_base_g      DECIMAL(12,2) NULL,
  denominator_actual_g    DECIMAL(12,2) NULL,
  normalized              TINYINT(1) NOT NULL DEFAULT 0,
  block_reason            VARCHAR(40) NOT NULL DEFAULT 'NONE',
  excluded_ingredients    JSON NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_snapshot_log_id (cooking_log_id, id),
  CONSTRAINT fk_snapshot_log FOREIGN KEY (cooking_log_id)
    REFERENCES cooking_log (id) ON DELETE RESTRICT,
  CONSTRAINT ck_snapshot_block CHECK (block_reason IN
    ('NONE','MISSING_MAIN_WEIGHT_BASE',
     'MISSING_MAIN_WEIGHT_ACTUAL','DENOMINATOR_MISMATCH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_snapshot_taste (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_id  BIGINT UNSIGNED NOT NULL,
  taste        VARCHAR(20) NOT NULL,
  base_score   DECIMAL(14,4) NULL,
  actual_score DECIMAL(14,4) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_snapshot_taste (snapshot_id, taste),
  CONSTRAINT fk_st_snapshot FOREIGN KEY (snapshot_id)
    REFERENCES analysis_snapshot (id) ON DELETE RESTRICT,
  CONSTRAINT ck_st_taste CHECK (taste IN
    ('SWEET','SALTY','SOUR','SPICY','UMAMI','BITTER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE cooking_log ADD CONSTRAINT fk_log_latest_snapshot
  FOREIGN KEY (id, latest_snapshot_id)
  REFERENCES analysis_snapshot (cooking_log_id, id)
  ON DELETE RESTRICT;

CREATE TABLE cooking_log_evaluation (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  cooking_log_id BIGINT UNSIGNED NOT NULL,
  taste_type     VARCHAR(20) NOT NULL,
  rating         VARCHAR(20) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
             ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_eval_log_taste (cooking_log_id, taste_type),
  CONSTRAINT fk_eval_log FOREIGN KEY (cooking_log_id)
    REFERENCES cooking_log (id) ON DELETE RESTRICT,
  CONSTRAINT ck_eval_taste CHECK (taste_type IN
    ('SWEET','SALTY','SOUR','SPICY','UMAMI','BITTER')),
  CONSTRAINT ck_eval_rating CHECK (rating IN
    ('WEAKER','SIMILAR','STRONGER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE analysis_feedback (
  id                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  analysis_snapshot_id BIGINT UNSIGNED NOT NULL,
  helpful              BOOLEAN NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
             ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_feedback_snapshot (analysis_snapshot_id),
  CONSTRAINT fk_feedback_snapshot FOREIGN KEY
    (analysis_snapshot_id)
    REFERENCES analysis_snapshot (id) ON DELETE RESTRICT,
  CONSTRAINT ck_feedback_helpful CHECK (helpful IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================================
-- 추가 (Auth JWT 구현 단계, 2026-10-23): password_reset_token
-- 사유: 상세 설계 2단계 Auth 명세는 비밀번호 재설정 토큰의 "API 형태"만 확정하고
-- 저장소·유효시간은 미확정으로 남겼다. refresh_token과 같은 원칙(원문 저장 금지,
-- SHA-256 해시만 저장)으로 전용 테이블을 신설한다 — 재설정 토큰을 refresh_token에
-- 섞으면 교체 발급 로직과 충돌하므로 분리했다. 유효시간 기본값은 30분.
-- =====================================================================
CREATE TABLE password_reset_token (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id    BIGINT UNSIGNED NOT NULL,
  token_hash CHAR(64) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  used_at    DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uq_pwreset_hash (token_hash),
  KEY idx_pwreset_user (user_id),
  CONSTRAINT fk_pwreset_user FOREIGN KEY (user_id)
    REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;
