---
name: create-exercise
description: Create or update an exercise definition, 2-frame WebP illustrations (standalone, grouped bench-angle exercises, or close-up scenes), and catalog tests in Overfit.
---

# Creating a New Exercise in Overfit

Exercises in Overfit are repository-defined only (there are no user-created custom exercises). Every exercise is declared by a single JSON file in `exercises/definitions/<id>.json`.

From that single JSON file, two build steps automatically wire the exercise into both **Android** and **Web** with zero UI code changes:

1. **Exercise Image Engine** (`exercises/engine/generate.mjs`) validates metadata and scene guardrails, renders 512×512 WebP frames into `exercises/generated/exercises/`, and writes `exercises/generated/catalog.json`.
2. **Gradle catalog generator** (`:shared:generateExerciseCatalog` in `shared/build.gradle`) generates `GeneratedExercises.kt` directly from `exercises/definitions/*.json`, which feeds both Android (`:android`) and Web (`:shared` Kotlin/JS → `web/core/overfit.mjs`).

---

## Step 1 — Verify Real Biomechanics First

Before placing any coordinates, check real lifting form for the movement:
- Grip orientation (`overhand`, `underhand`, or `neutral`), wrist stacking (neutral, never hyperextended), and elbow path.
- Equipment support and physics (e.g. bench angle, bar passing behind vs in front of body, opaque plates).
- Start vs peak position so the two frames unmistakably communicate the movement.

---

## Step 2 — Author `exercises/definitions/<id>.json`

### Naming & Metadata Rules (Enforced at Build Time)

| Field | Rule |
| --- | --- |
| `id` | Kebab-case matching `/^[a-z0-9]+(?:-[a-z0-9]+)*$/`; filename **must** be `<id>.json`. |
| `name` | Human-readable title (e.g. `"Barbell Squat"`, `"Incline Dumbbell Bench Press"`). Never include numeric degrees (`30°`). |
| `category` | One of: `chest`, `back`, `shoulders`, `arms`, `legs`, `core`. |
| `weighted` | Optional boolean, defaults to `true`. Set `"weighted": false` **only** for pure bodyweight rep-based exercises (e.g. push-ups, crunches, pistol squats, side hip raise). Weighted tools like `"Gripper"` or `"Elastic Band"` stay `weighted: true` (omit the field). |
| `equipment` | Human-readable equipment string — see strict rules below. |
| `group` | Optional kebab-case group ID matching `/^[a-z0-9]+(?:-[a-z0-9]+)*$/`. Exercises sharing a `group` **must** share the same `category`. They appear as one card with left/right arrows (`‹` / `›`) in **Add exercise** so the user cycles angles/variations before adding, and become normal standalone exercises once added. |
| `groupOrder` | Optional non-negative integer controlling arrow order within `group` (e.g. `1` Flat → `2` Low Incline → `3` Incline → `4` High Incline). |
| `frames` | **Strictly 2 frames** (`IMAGES_PER_EXERCISE = 2`) per exercise JSON file. |

### Strict Equipment & Grouped Exercise Conventions

- **Never write `"Bodyweight"` as equipment.** Leave `"equipment": ""` when no physical equipment is used.
  - Right: `"weighted": false, "equipment": ""` (`close-grip-push-up.json`)
  - Wrong: `"equipment": "Bodyweight"` (rejected by `generate.mjs` and tests)
- **Never write generic `"Bench"`.** Always specify the exact bench angle (`"Flat Bench"`, `"Low Incline Bench"`, `"Incline Bench"`, `"High Incline Bench"`, `"Decline Bench"`).
  - Right: `"equipment": "Barbell & Flat Bench"`
  - Wrong: `"equipment": "Barbell & Bench"` (rejected by `generate.mjs` and tests)
- **Grouped exercises are separate standalone JSON files — never inline variant boxes.** Use names only (never numeric degrees) and only offer biomechanically sensible angles (e.g. `Flat`, `Low Incline`, `Incline`, `High Incline` for Dumbbell Bench Press — never `Decline`, never `"30° Incline"`). Once added to a workout, users cannot switch angles on that row.
  - Right: 4 files (`flat-dumbbell-bench-press.json`, `low-incline-dumbbell-bench-press.json`, `incline-dumbbell-bench-press.json`, `high-incline-dumbbell-bench-press.json`), each with `"group": "dumbbell-bench-press"` and `"groupOrder": 1..4`.
  - Wrong: Putting multiple angles inside one exercise JSON or showing angle switch boxes in Plan edit mode.

### Schema Shapes

#### A. Standard standalone exercise (full-body)

```json
{
  "id": "barbell-hip-thrust",
  "name": "Barbell Hip Thrust",
  "category": "legs",
  "equipment": "Barbell & Flat Bench",
  "frames": [
    {
      "label": "Bottom",
      "figure": { "...": "..." },
      "equipment": [ { "type": "floor", "y": 456, "layer": "behind" } ],
      "arrows": [ { "type": "straight", "from": [256, 320], "to": [256, 260] } ]
    },
    {
      "label": "Top",
      "figure": { "...": "..." },
      "equipment": [ { "type": "floor", "y": 456, "layer": "behind" } ],
      "arrows": [ { "type": "straight", "from": [256, 260], "to": [256, 320], "dashed": true } ]
    }
  ]
}
```

#### B. Grouped exercises (e.g. named bench angles)

Each angle is its own `exercises/definitions/<id>.json` file generating `<id>_1.webp` and `<id>_2.webp`, linked only by shared `"group"` and ordered via `"groupOrder"`. See `exercises/definitions/*-dumbbell-bench-press.json` for a complete 4-angle example:

```json
{
  "id": "low-incline-dumbbell-bench-press",
  "name": "Low Incline Dumbbell Bench Press",
  "category": "chest",
  "equipment": "Dumbbells & Low Incline Bench",
  "group": "dumbbell-bench-press",
  "groupOrder": 2,
  "frames": [
    { "label": "Bottom", "figure": { "...": "..." }, "equipment": [ "..." ], "arrows": [ "..." ] },
    { "label": "Top", "figure": { "...": "..." }, "equipment": [ "..." ], "arrows": [ "..." ] }
  ]
}
```

In both Web and Android, `searchExerciseGroups(query, category)` collapses matching members of the same `group` into one picker card with left/right arrows (`‹` / `›`) and a `k / N` counter. If a search query matches only one member (e.g. `"high incline"`), that member renders directly as a normal single card without arrows.

> **Renaming or splitting an existing exercise ID:** Add a backward-compatible mapping in `resolveExercise()` inside `shared/src/commonMain/kotlin/com/pexers/overfit/core/Catalog.kt` so existing saved plans and 10-year quarterly history migrate automatically without losing PRs.

#### C. Close-up / zoomed exercise

Omit `figure` and declare `"scene"` + `"params"` (both frames must use the same scene):

```json
{
  "id": "hand-grip",
  "name": "Hand Gripper Squeeze",
  "category": "arms",
  "equipment": "Gripper",
  "frames": [
    {
      "label": "Open",
      "scene": "hand-gripper",
      "params": { "coil": [256, 114, 24], "handleA": [194, 360], "handleB": [336, 344], "handleW": 18, "openness": 1 },
      "arrows": [
        { "type": "straight", "from": [98, 272], "to": [144, 272] },
        { "type": "straight", "from": [430, 272], "to": [384, 272] }
      ]
    },
    {
      "label": "Squeeze",
      "scene": "hand-gripper",
      "params": { "coil": [256, 114, 24], "handleA": [234, 362], "handleB": [274, 362], "handleW": 18, "openness": 0 },
      "arrows": [
        { "type": "straight", "from": [144, 272], "to": [98, 272], "dashed": true },
        { "type": "straight", "from": [384, 272], "to": [430, 272], "dashed": true }
      ]
    }
  ]
}
```

---

## Step 3 — Choose or Register a Scene

Registered scenes live in `exercises/engine/scenes/index.mjs`:

- **`full-body`** (default when `"scene"` is omitted) — side or front canonical athlete + equipment primitives (`floor`, `barbell`, `bench`, `inclineBench`, `dumbbell`, `wall`, `band`).
- **`hand-gripper`** (`exercises/engine/scenes/closeups/hand-gripper.mjs`) — hand squeezing a torsion gripper.
- **`arm-wrestling`** (`exercises/engine/scenes/closeups/arm-wrestling.mjs`) — zoomed forearm/hand + belt + hanging plates (`mode: "pronation" | "rising"`).

### Adding a New Close-Up Scene Archetype

**Never** bolt close-up special cases onto `exercises/engine/generate.mjs` or `exercises/engine/scenes/full-body/`. Instead:

1. Create `exercises/engine/scenes/closeups/<scene-id>.mjs` reusing `exercises/engine/lib/theme.mjs` (`BG`, `FILL`, `FILL_FAR`, `INK`, `INK_FAR`, `INK_DETAIL`, `EQUIP`, `STROKE`, `EQUIPMENT`) and `exercises/engine/lib/geom.mjs`.
2. Export a default object implementing:
   ```js
   export default {
     id: '<scene-id>',
     validate(frame, tag) { /* enforce params & bounds */ },
     validatePair(frame0, frame1, label) { /* optional cross-frame checks */ },
     render(frame) { return [ /* SVG element strings */ ]; },
   };
   ```
3. Register it in `exercises/engine/scenes/index.mjs` inside `SCENES`.

---

## Step 4 — Obey All Full-Body Guardrails & Arrow Rules

The full-body validator (`exercises/engine/scenes/full-body/validate.mjs`) enforces **Guardrails 0–6** plus cross-frame consistency. Never weaken or bypass them.

### Movement Arrows (`exercises/engine/lib/arrows.mjs`)

- Both frames must have the **exact same number of arrows**.
- Supported types:
  - `"straight"`: `{ "type": "straight", "from": [x, y], "to": [x, y], "dashed": false }`
  - `"arc"`: `{ "type": "arc", "from": [x, y], "control": [cx, cy], "to": [x, y], "dashed": false }`
  - `"rotate"`: `{ "type": "rotate", "center": [cx, cy], "rx": 24, "ry": 50, "rot": 0, "startDeg": 106, "endDeg": -96 }`
- **Polarity convention:**
  - **Solid** (`dashed: false` or omitted) = **concentric / muscle-forcing phase** (pressing, lifting, pulling, curling, standing up).
  - **Dashed** (`"dashed": true`) = **eccentric / return phase** (lowering back to start).
- **Guardrail 3 (Clearance):** Every sampled arrow point must stay `≥ 16px` clear of the head, all barbell/dumbbell plates, and (for non-`rotate` arrows) all limbs.

### Guardrails 0–5 Quick Reference (`exercises/engine/lib/theme.mjs`)

- **Guardrail 0 — Canonical head, neck & spine:**
  - `head`: `[hx, hy, 0.96, rotDeg, "side"|"front", facing]` (`headScale` must be `0.96 ± 0.01`).
  - `figure.neck` must match `torso.neck` within `1.5px`.
  - Neck length `[22, 35]` (nominal `28`); neck twist `≤ 48°` from head axis (`≤ 32°` front head-to-spine).
  - `torso.canonical` must be `"side"` or `"front"`; spine length `[112, 136]` (nominal `124`); side head view & facing must agree with torso.
- **Guardrail 1 — Canonical limbs & cross-frame conservation:**
  - Near widths: `upperW: 10.6`, `lowerW: 8.0`, `thighW: 16.8`, `calfW: 10.8`.
  - Far widths (side view `armR` / `legR`): `upperW: 10.0`, `lowerW: 7.5`, `thighW: 16.0`, `calfW: 10.2`.
  - Bone lengths: `upperArm [54, 74]` (`38` if `foreshortened: true`), `forearm [50, 70]` (`40` if `foreshortened: true`), `thigh [72, 92]` (`36` if `foreshortened: true`), `calf [68, 88]` (`56` if `foreshortened: true`).
  - Joint attachment: shoulder within `22px` of torso shoulder anchor; hip within `20px` of torso hip anchor.
  - Cross-frame conservation: spine and non-foreshortened limb lengths must change by `≤ 8.5px` between frame 1 and frame 2.
- **Guardrail 2 — Grips & neutral wrists:**
  - Every gripping arm must declare `"grip": "overhand" | "underhand" | "neutral"` (non-gripping hands use `"free": true` or `"grip": "flat" | "open" | "fist"`).
  - Wrist must sit within `5.5px` of the barbell shaft or dumbbell handle.
  - With `gripAngle` set: forearm `≥ 40px` and wrist deviation `≤ 20°` from bar normal.
  - Front-view level-shoulder barbells: tilt `≤ 24px`.
  - EZ-bar (`ezBar: true`): wrists sit on inner W-bar segments (`d ≤ 4.5px`, `t ∈ [0.18, 0.82]`, `gripAngle` within `10°` of segment slope).
- **Guardrail 4 — Feet/shoes:**
  - Foot reach (`|foot.x - ankle.x|` for `flat`, Euclidean distance otherwise) must stay in `[16, 44]` px.
- **Guardrail 5 — Canonical equipment scale & 3D orientation:**
  - **Dumbbells:** `radius = 20`; side view uses `spread = 18`, `plateW = 12.5`, `layer: "mid"`; end view uses `view: "end"`, `layer: "front"`. `view` and `rot` are validated against camera view, grip, and forearm angle (`≤ 18°`).
  - **Barbells:** Plates must be **opaque** (never `translucent: true`). Side plate `R = 40`; front plates `13×40, |thickness| = 8`. Never draw the bar cutting through the body or floating across a near plate face.
  - **Benches:** Pad thickness `height` / `thickness = 18`, flat `legH = 78`. Incline seat must stay flat or tilt upward toward knees (never slope downward). Decline ab bench (`style: "declineAb"`) must rest its rear `spine[0]` and `frontPost[1]` on the floor (`floorY - 6.5`), with `rollerPads` `R = 11` attached via `legHolder.post`.

### Guardrail 6 — Body-on-Bench Cushion Clearance (Critical)

**Never place a bench pad centerline on top of the torso spine.** In side view, the athlete's silhouette protrudes behind the spine centerline (`neck → hip`), and bench pads have `18px` total thickness (`halfT = 9px`):

- `upperBack` (`t = 0.28`) protrudes **`21.5px`** behind the spine (`-spineFwd`).
- `midBack` (`t = 0.64`) protrudes **`15.5px`** behind the spine.
- `glute` (`t = 0.92`) protrudes **`21.5 + 0.65 × gluteExtra`** px behind the spine.
- `gluteBottom` sits at `hip.y + 17.5 + 0.45 × gluteExtra`.
- Seated thigh underside (`t = 0.35`) sits `thighW × 0.92` (`≈ 15.5px`) below the hip→knee centerline.

Guardrail 6 rejects any penetration `> 4.0px` into `inclineBench.backrest`, `inclineBench.seat`, or flat `bench` cushions.

**How to compute flush backrest coordinates:**
1. Compute the spine unit vector `u = normalize(hip - neck)` and its outward back normal `back = -spineFwd` (pointing behind the athlete's back).
2. Offset the backrest centerline **`30.5px`** (`21.5px` back protrusion + `9px` pad half-thickness) along `back`:
   ```
   padPoint(t) = lerp(neck, hip, t) + back * 30.5
   ```
   Extend slightly past `t = 0.0` (head/upper-trap support) and `t = 0.96` (hinge at hip).
3. Place `inclineBench.seat` centerline so its top surface (`seat.y - 9`) meets `gluteBottom` (`hip.y + 17.5`) and thigh undersides: `seat.y ≈ hip.y + 26.5`.
4. For flat `bench`, set `bench.y ≈ spineY + 21.5` (because `bench.y` is the **top** of the pad, not the centerline).

**Right vs Wrong example (Incline bench, `neck = [190, 232]`, `hip = [266, 330]`, `back ≈ [-0.79, 0.61]`):**
- **Wrong (body overlaps bench):** `backrest: [[176, 224], [250, 326]]` — only ~14px behind spine; `upperBack` penetrates **15.5px** into the cushion (fails Guardrail 6 and looks broken).
- **Right (body rests cleanly on top of cushion):** `backrest: [[160, 240], [238, 344]]` — ~30.5px behind spine along `back`; `upperBack` and `glute` rest flush on the cushion surface (`0–2px` natural contact).

---

## Step 5 — Generate, Visually Inspect Every Frame, and Sync Web Assets

1. Run the Exercise Image Engine in Docker:
   ```sh
   docker compose --profile exercises run --rm --build exercises
   ```
   If any guardrail fails, fix the geometry in the JSON definition (never disable the guardrail) and re-run.
2. Sync generated WebP files for local web serving/testing:
   ```sh
   cp -r exercises/generated/exercises/. web/exercises/
   rm -f web/exercises/catalog.json
   ```
   *(Android reads `exercises/generated/exercises/` directly via `android/build.gradle` `sourceSets.main.assets`.)*
3. **Visually inspect EVERY generated WebP frame** (`exercises/generated/exercises/<id>*.webp`) before moving on:
   - Check hands/wrists are cleanly attached to bars/dumbbells with natural anatomy.
   - Check body rests **on** bench cushions with zero overlap and zero floating gap.
   - Check barbell shafts never pass through the body or across a near plate face, and plates are opaque.
   - Check arrows are unobstructed, symmetric across frame 1 & frame 2, and follow solid=concentric / dashed=eccentric polarity.
   - For grouped exercises, inspect **all** member frames (`_1.webp` and `_2.webp` for every exercise in the group).

---

## Step 6 — Update Catalog Tests & Verify Both Apps

Adding an exercise changes catalog counts asserted by both the Kotlin and Node test suites. Update:

1. **`shared/src/jvmTest/kotlin/com/pexers/overfit/core/CoreTest.kt`**
   - Update `assertEquals(<N>, EXERCISES.size)` (and `searchExerciseGroups("", "all").size` if adding an ungrouped exercise or a new group).
   - If `"weighted": false`, add the new `id` to the `bodyweightIds` expected set.
   - If the exercise belongs to a `group`, add assertions covering its `groupOrder`, equipment, and `searchExerciseGroups(...)` behavior.
2. **`test/core.test.js`**
   - Update `assert.equal(catalog.length, <N>)`, `assert.equal(dbGroups.length, <G>)`, and `assert.equal(totalFrames, 2 * <N>)`.
   - If `"weighted": false`, add the new `id` to `bodyweightIds`.
   - If grouped, assert `core.findExerciseGroups(...)` ordering, equipment, and narrowed search behavior.

### Run Full Verification

Run the full CI-equivalent check script:

```sh
sh check.sh
```

Or run targeted fast checks during iteration:

```sh
# 1. Shared JVM tests, Kotlin/JS core build, Android unit tests + debug APK
docker compose --profile android up -d --build android
docker compose exec -T android ./gradlew \
  :shared:jvmTest \
  :shared:compileProductionExecutableKotlinJs \
  :android:testDebugUnitTest \
  :android:assembleDebug \
  --console=plain

# 2. Refresh local compiled JS core + WebP images, then run Node tests
cp shared/build/compileSync/js/main/productionExecutable/kotlin/overfit-shared.mjs web/core/overfit.mjs
cp -r exercises/generated/exercises/. web/exercises/
docker run --rm -v "$PWD:/work" -w /work node:26-alpine node --test test/core.test.js
```

Finally, verify the new exercise in the live web app (`http://localhost:8080` or `http://localhost:8081`):
- Appears under its category and via the **Add exercise** search box (without changing dialog height); if grouped, left/right arrows (`‹` / `›`) cycle cleanly through the group with the `k / N` counter.
- Once added, displays cleanly as a standalone exercise (no angle switcher boxes) in **Plan** edit mode, **Exercise Inspector**, **Train** active stage, and **Statistics** progression dropdown.

## Naming standard

`name` = **[Position] [Variation] [Equipment] Movement**, Title Case, singular, hyphenated compounds, no commas or parentheses.
- Position (only when it changes the exercise): Standing, Seated, Lying, Incline, Decline, Bent-Over.
- Variation: Single-Arm, Alternating, Close-Grip, Flat/Low Incline/High Incline.
- Equipment: Barbell, EZ-Bar, Dumbbell, Band, Belt, Hand Gripper (omit for bodyweight).
- Movement: the standard gym term (Bench Press, Back Squat, Hammer Curl, Lateral Raise, Triceps Extension, Wall Sit).
- Name must match the drawing (e.g. no "Arnold" unless the frames show the palm rotation).
Good: `Seated Dumbbell Shoulder Press`, `Incline Single-Arm Dumbbell Curl`, `Close-Grip Push-Up`. Bad: `Push-ups, Close Grip`, `Pistol Squats`, `Deadlift`.
Frame labels are short phase names: `Start`/`Bottom`/`Lowered` → `Lockout`/`Peak`/`Top`.

