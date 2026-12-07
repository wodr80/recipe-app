# Recipe App — Full-stack Recipe Management & Taste Analysis

A full-stack web application that stores recipes, records what you actually cooked, and analyzes how the taste profile changed between the recipe baseline and the cooking log — e.g. sweetness **3.2 → 6.4 (+100%)** after doubling sugar.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | React 19 + TypeScript + Vite (18 screens, SC-01–SC-18, 3-tab app shell) |
| Backend | Spring Boot 3.5.16 / Java 21 — Spring Web, Data JPA, Security, Validation, jjwt 0.12.6 |
| Database | MySQL 8 (`schema.sql`); MariaDB 10.11 also verified (`schema_mariadb.sql`), 22 tables |
| Infra | Docker Compose one-command local setup |

## Key features

- **JWT authentication** — 30-minute access tokens, refresh tokens stored only as SHA-256 hashes with rotation and reuse detection (a reused token returns `401 REFRESH_REUSED` and invalidates every token of that user). Signup, login, refresh, logout and password-reset endpoints; all other endpoints require authentication.
- **Cooking log & taste analysis (core)** — ingredient quantities are normalized through unit conversion and taste coefficient sets to produce per-taste scores (sweet, salty, etc.). Each cooking log keeps analysis snapshots with history, re-analysis, and user feedback. Covered by golden tests GT-1–GT-6 plus API integration suites (58 test methods across 8 test classes).
- **Draft-to-confirm recipe workflow** — `PUT /api/v1/recipes/{id}/draft`. Stir-fry/grill drafts (version 0) can be saved without a main-ingredient weight; `POST /recipes/{id}/confirm` refuses to advance and returns `400 MAIN_WEIGHT_REQUIRED` until the weight is supplied.
- **Recipe versioning** — immutable versions with listing and lookup by version number.
- **Recipe collection from URL** — `POST /api/v1/collections/url` with structuring status, so a recipe can be imported and then structured step by step.
- **Ingredient search** — master ingredient data with aliases and substitutes (`/ingredients/{id}/substitutes`).
- **Account management** — `/me`, `/me/summary`, soft-delete request (tokens invalidated, personal data soft-deleted), `/me/export` reserved (501).

## Run locally

Requires Docker (Docker Desktop on Windows/macOS).

```bash
git clone https://github.com/wodr80/recipe-app.git
cd recipe-app
docker compose up --build
```

Then open **http://localhost:5173**.

- Services: MySQL 8 on `3306` (database `recipe_app`, user `recipe`), backend on `8080`, frontend dev server on `5173` (proxies `/api` to the backend).
- The schema and a development seed are applied automatically on first start (empty DB volume only). `docker compose down -v` resets everything.
- The first build takes a few minutes (backend Maven build).
- No Docker? `LOCAL_RUN.md` (Korean) has the manual path: JDK 21, Maven 3.9+, Node 24, MySQL 8.

> ⚠️ **Development-only secrets.** The database passwords and `JWT_SECRET` in `docker-compose.yml` are local-development defaults. Do not use them in production. `JWT_SECRET` must be at least 32 bytes or the backend refuses to start.

### Demo path

1. Sign up with any email + password (8+ chars, 2 of letter/digit/special).
2. Create a recipe: category *stir-fry/grill*, main ingredient pork 500 g, seasonings sugar 2 tbsp + soy sauce 1 tbsp → save.
3. Press **Confirm** to reach the READY state.
4. Write a cooking log, changing only sugar from 2 → 4 tbsp.
5. Analysis shows sweetness **3.2 → 6.4 (+100%)**, saltiness 1.4, with sugar listed as the changed seasoning.

## Project layout

```
backend/    Spring Boot application
            com.devnest.recipe.{auth, recipe, cooking, taste, ingredient, collection, my, common}
frontend/   React + TypeScript + Vite SPA (18 screens)
db/         schema.sql (MySQL 8), schema_mariadb.sql, seed_dev.sql, probe_setup.sql
docker-compose.yml
LOCAL_RUN.md  Detailed local run guide (Korean)
```

## API surface (base path `/api/v1`)

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/signup`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/password-reset/request`, `/auth/password-reset/confirm` |
| Recipes | `GET/POST /recipes`, `GET/PATCH/DELETE /recipes/{id}`, `PUT /recipes/{id}/draft`, `POST /recipes/{id}/confirm`, `POST /recipes/{id}/confirm-and-cook`, `GET/POST /recipes/{id}/versions`, `GET /recipes/{id}/versions/{versionNo}`, `GET /recipes/{id}/cooking-logs`, `GET /recipes/{id}/collection-status`, `POST /recipes/{id}/start-structuring` |
| Cooking logs | `GET/POST /cooking-logs`, `GET/PATCH/DELETE /cooking-logs/{logId}`, `PATCH /cooking-logs/{logId}/evaluation` |
| Taste analysis | `GET /cooking-logs/{logId}/analysis`, `POST .../reanalyze`, `GET .../snapshots`, `GET .../snapshots/{snapshotId}`, `PATCH .../analysis/feedback` |
| Ingredients | `GET /ingredients`, `GET /ingredients/{ingredientId}`, `GET /ingredients/{ingredientId}/substitutes` |
| Collections | `POST /collections/url` |
| Account | `GET/PATCH /me`, `GET /me/summary`, `POST /me/delete-request`, `GET /me/export` |

## Verification status

- **Verified:** schema creation on MariaDB 10.11 (22 tables, 0 errors; the original DDL uses a MySQL 8-only collation), integrity probes (composite FKs, uniqueness), golden tests GT-1–GT-6, and the full auth → recipe → confirm → cook → analysis flow end to end.
- **Not executed:** the Docker Compose stack itself — the development environment had no Docker, so `docker-compose.yml` and both Dockerfiles were checked statically (syntax, paths, environment variables) only.
- Password-reset email delivery is a stub in dev/test; the SMTP implementation is wired only for the `prod` profile.
