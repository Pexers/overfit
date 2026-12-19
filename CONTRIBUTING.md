# Contributing to Overfit

Read [AGENTS.md](AGENTS.md) before changing shared logic, the exercise schema, or the synced JSON formats.

## Project structure

```
exercises/  Standalone Exercise Image Engine (Dockerfile + JSON definitions → 512x512 WebP + catalog.json)
shared/     Kotlin Multiplatform core (catalog, color-coded weights, v2 plans, quarterly history, stats, backup, SemVer)
android/    Jetpack Compose (Material 3) app + Google Drive sync + GitHub Releases APK auto-updater (no widget)
web/        Static ES-module PWA (plain HTML, CSS, JS, SVG charts, Service Worker)
fixtures/   Shared JSON fixtures tested by JVM core, Node web, and Android suites
test/       Node.js tests for compiled core, generated exercise images, and web wiring
```

## Stack

| Part | Built with |
| --- | --- |
| Exercise engine | Node 26 + `rsvg-convert` + `cwebp` (`exercises/Dockerfile`) |
| Shared core | Kotlin Multiplatform (JVM + JS) |
| Android | Jetpack Compose (Material 3), `HttpURLConnection`, Google Identity; JUnit + Robolectric |
| Web | Plain HTML, CSS, ES modules, SVG charts, Service Worker, Google Identity Services; esbuild; Node test runner |
| Sync & updates | Google Drive REST v3 (`drive.appdata`), GitHub Releases API (`SHA256SUMS.txt` verification) |
| Tooling | Gradle, JDK 25, Docker Compose, GitHub Actions |

## Adding an exercise

Custom exercises are not user-created; they live in the repository so illustrations stay uniform and lightweight. See the full step-by-step skill in [`.github/skills/create-exercise/SKILL.md`](.github/skills/create-exercise/SKILL.md).

1. Add a single file `exercises/definitions/<id>.json` with `id`, `name` (never numeric degrees), `category` (`chest`, `back`, `shoulders`, `arms`, `legs`, `core`), `equipment` (leave `""` for no equipment — never `"Bodyweight"` — and always specify bench angles like `"Flat Bench"` instead of generic `"Bench"`), optional `"group"` + `"groupOrder"` (for related standalone variations cycled with left/right arrows in the **Add exercise** picker before adding), and **strictly 2 `frames`**.
   - **Full-body exercises** omit `"scene"` (defaulting to `"full-body"`) and provide `figure`, `equipment`, and `arrows`.
   - **Close-up / zoomed exercises** declare `"scene": "<scene-id>"`, `"params": { ... }`, and `arrows`. To introduce a new close-up family, add one self-contained module under `exercises/engine/scenes/closeups/<scene-id>.mjs` exporting `{ id, validate, validatePair?, render }` (reusing `lib/{theme,geom}.mjs`) and register it in `exercises/engine/scenes/index.mjs`.
2. Follow the mandatory **Illustration Authoring Rules** (enforced at build time by `exercises/engine/generate.mjs` and each scene's validator):
   - **Exactly 2 frames** per exercise using the same registered scene so every lift clearly demonstrates movement.
   - **Single canonical athlete (`ANATOMY` spec in `exercises/engine/lib/theme.mjs`)** — every `full-body` exercise uses identical 1:1 proportions (`headScale: 0.96`, `neckLen: 28`, `torsoLen: 124`, `upperArmLen: 66`, `forearmLen: 62`, `thighLen: 82`, `calfLen: 78`, `soleH: 14`, near limb widths `10.6/8.0/16.8/10.8`, far `10.0/7.5/16.0/10.2`). Full-body torsos must use `canonical: "side"` or `canonical: "front"`, `figure.neck` must match `torso.neck`, cervical alignment must stay natural (`≤ 48°`, `≤ 32°` front), and bone lengths must be conserved across both frames (`≤ 8.5px` delta).
   - **Canonical equipment scale & 3D dumbbell orientation (`EQUIPMENT` spec in `exercises/engine/lib/theme.mjs`)** — dumbbells (`radius: 20`, side `spread: 18`, `plateW: 12.5`), opaque Olympic barbell plates (`R: 40`, never translucent; front `13×40`, `|thickness|: 8`), close-up plates (`closeupPlateR: 38`), elastic bands, unified FID flat/incline benches (`height/thickness: 18`, `legH: 78`, flat/upward seat tilt), and floor-resting sloped decline ab benches (`style: "declineAb"`, `thickness: 18`, `rollerPads` `R: 11`) must keep identical dimensions across every exercise. Dumbbell `view` (`"side"` vs `"end"`) and `rot` are validated automatically against camera angle and grip (`"neutral"` vs `"overhand"`/`"underhand"`).
   - **Body-on-bench cushion clearance (Guardrail 6)** — athlete back, glutes, and seated thighs must rest **on** bench cushions (`≤ 4.0px` max compression), never overlapping or sinking into pads (side-view backrest centerline sits `30.5px` behind the spine along `-spineFwd`).
   - **True 3D equipment physics** — barbell shafts must enter and exit plate hubs naturally (front-side hub hole, rear shaft occluded behind near plate, never drawn floating across the front of a disc).
   - **Hands locked onto the bar/dumbbell** — wrists must land directly on the bar or handle (`≤ 5.5px` tolerance).
   - **Explicit grip orientation** — every barbell/dumbbell arm must declare `"grip": "overhand" | "underhand" | "neutral"` (plus `"gripFace"` / `"palmSide"` as appropriate) so upper-hand (pronated), down-hand (supinated), and neutral hammer grips are immediately distinguishable in the artwork.
   - **Clean movement arrows & polarity** — arrows must stay at least `16px` away from the body and equipment with zero overlap; **solid** arrows always show the concentric / muscle-forcing movement, and **dashed** arrows always show the return / eccentric movement.
3. Run `docker compose --profile exercises run --rm --build exercises` (or `sh check.sh`). The engine validates all guardrails, renders `512×512` WebP frames into `exercises/generated/`, and Gradle automatically updates the shared Kotlin catalog for both Android and Web.
4. Visually inspect every rendered WebP frame at 1:1 and zoomed around the hands, shoulders, bench contact, plates, and arrows, then update catalog count assertions in `shared/src/jvmTest/kotlin/com/pexers/overfit/core/CoreTest.kt` and `test/core.test.js`.

## Development

Everything builds and runs in Docker:

| Task | Command |
| --- | --- |
| Full check + local web app (http://localhost:8080) | `sh check.sh` |
| Run Exercise Image Engine only | `docker compose --profile exercises run --rm --build exercises` |
| Live web dev server (http://localhost:8081) | `docker compose --profile dev up -d dev` |
| Web tests only | `docker compose run --rm --build test` |
| Android tests & debug APK | `docker compose --profile android up -d --build android` then `docker compose exec android ./gradlew :shared:jvmTest :android:testDebugUnitTest :android:assembleDebug` |

## Self-hosting & releases

- **Google Cloud:** Enable the Google Drive API with scope `https://www.googleapis.com/auth/drive.appdata`. Create a **Web** OAuth client (set its ID in [`web/config.js`](web/config.js)) and **Android** OAuth clients for `com.pexers.overfit` (release keystore SHA-1) and `com.pexers.overfit.debug` (debug keystore SHA-1).
- **GitHub Pages:** Set Pages source to **GitHub Actions** ([`.github/workflows/cicd.yml`](.github/workflows/cicd.yml)).
- **Android releases:** Configure `KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` repo secrets. Merges to `main` automatically compute the next SemVer version from Conventional Commits, sign `overfit.apk`, compute `SHA256SUMS.txt`, and publish a GitHub Release that installed Android apps automatically pick up.
