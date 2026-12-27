# AGENTS.md

Overfit uses a standalone Exercise Image Engine (`exercises/`), Kotlin Multiplatform core (`shared/`), Jetpack Compose Android app (`android/`), plain ES-module web PWA (`web/`), and Google Drive `drive.appdata` sync. See [CONTRIBUTING.md](CONTRIBUTING.md) for project structure, stack, and Docker commands.

## Commands

- Test both apps and refresh the local web app on `:8080`: `sh check.sh`.
- After editing `exercises/engine/**`, rebuild the image with `docker compose --profile exercises run --rm --build exercises` because `COPY engine/` bakes the engine into the image, then copy `exercises/generated/exercises/*.webp` to `web/exercises/`.
- Inspect all exercises live at http://localhost:8081/dev/ with `docker compose --profile dev up -d dev` (`dev/nginx.dev.conf` disables caching). Reload after regenerating images.

## Architecture

- Keep all business logic in `shared/src/commonMain` (workouts, schedules, KG/lbs, `WEIGHT_BANDS`, quarterly history, `YYYY-MM-DD#<workoutId>` entries with tombstones, PR/stats, JSON backup, SemVer). Web imports it via `web/core/overfit.mjs` (`Web.kt`), and Android consumes `:shared` directly.
- Keep `web/` as plain ES modules with no framework or bundler, and add any new offline file to `SHELL` in `web/sw.js`.
- Android automatic updates (`update/` package: `AppUpdater.kt`, `UpdateManager.kt`, `UpdateUi.kt`) read GitHub Releases `/releases/latest` with `ETag` caching, compare SemVer with `isNewerVersion` (`0.0.0-dev` never prompts), make sure that the APK SHA-256 matches the release asset digest or `SHA256SUMS.txt`, and install through `PackageInstaller` sessions.
- Declare Gradle dependencies in `gradle/libs.versions.toml` and use JDK 25 everywhere.

## Product and design

- Keep identical terminology, three primary menus (Plan, Train as default, Statistics) plus Settings, standardized top bars, and 38dp pill action buttons across web and Android. Never use platform-specific jargon.
- Plan shows saved workouts only (no weekday strip or nested clickable exercise previews), and Workout Editor uses explicit `Save` / `Discard` draft buffering. Active training locks navigation until finished or discarded and holds Wake Lock only during active training (never edit mode).
- Use the PostHog-inspired warm beige palette (`#EFEFE8` / `#FAF9F4` light, `#141614` / `#1C1F1C` dark) with Deep Forest Pine (`#1F5E48` / `#4EB38B`), Warm Gold (`#B97A00` / `#EBB338`), and Slate Blue (`#2E5B88` / `#6CA4DB`). Render PowerBlock weight colors as a left-side vertical rail on a neutral chip, never a number inside a colored square.

## Exercises and Drive format

- Follow [`.github/skills/create-exercise/SKILL.md`](.github/skills/create-exercise/SKILL.md) when adding or editing an exercise. Canonical dimensions live in `exercises/engine/lib/theme.mjs`, and Guardrails 0-6 live in `exercises/engine/scenes/full-body/validate.mjs`.
- Custom user exercises are intentionally excluded. Put new close-up exercise families in isolated modules under `exercises/engine/scenes/closeups/` instead of adding special cases to full-body rendering.
- Before drawing or editing an exercise, examine real lifting form references. Visually inspect every rendered WebP frame before shipping.
- Drive sync stores `overfit.json` (`PLAN_VERSION = 3`) and `overfit-history-YYYY-Q#.json` (`HISTORY_VERSION = 2`, keyed by `YYYY-MM-DD#<workoutId>`). Completed sets serialize as `[weightKg, reps]` and skipped sets as `[weightKg, reps, 1]` (excluded from PRs, volume, counts, and latest weights). Keep v1/v2 auto-migration working, allow replacing corrupt files from the sync dialog, never overwrite future-version files, and bump version constants for breaking changes.

## Boundaries

- Never bypass or loosen build-time checks in `exercises/engine/` to make a pose fit. Adjust the pose or joint coordinates instead.
- Never copy `dev/` into the shipped web image or Android assets.
- Never add an Android home-screen widget.
- Never use orange in the UI palette.
