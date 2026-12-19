<div align="center">

<h1>Overfit</h1>

**Plan your week. Lift. Track ten years of progress.**

[![CI/CD](https://github.com/Pexers/overfit/actions/workflows/cicd.yml/badge.svg)](https://github.com/Pexers/overfit/actions/workflows/cicd.yml)
[![Release](https://img.shields.io/github/v/release/Pexers/overfit?label=APK)](https://github.com/Pexers/overfit/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-1F5E48?logo=android&logoColor=white)](#android)
[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-2E5B88?logo=kotlin&logoColor=white)](shared)

[**Open the web app**](https://pexers.github.io/overfit/) ·
[**Download APK**](https://github.com/Pexers/overfit/releases/latest/download/overfit.apk) ·
[Releases](https://github.com/Pexers/overfit/releases)

</div>

---

Overfit is a fast, distraction-free gym workout planner and 10-year PR tracker for **Android** and the **web**, sharing a single Kotlin Multiplatform core and syncing directly through your Google Drive.

## Features

- **Three focused menus: Plan, Train, Statistics.**
  - **Plan:** Build reusable saved workouts with body-part categories (`Chest`, `Back`, `Shoulders`, `Arms`, `Legs`, `Core`), sets, reps, and color-coded weights, then assign any workout to one or multiple weekdays (including multiple workouts on the same day). Focused on your saved workouts (no weekday strip): each workout card shows a concise capped exercise preview by default and has its own **Edit / Done** mode where all exercises can be managed and the workout can be deleted.
  - **Train (default middle tab):** Opens directly on today’s highlighted weekday so you can start lifting in one tap. Pre-start workout cards stay compact with the same capped exercise preview; starting a workout expands all exercises and locks navigation until you finish or discard it. Completed sessions sit in a single tinted **Workout log** panel with **Personal Record** highlights, clearly separated from the day’s scheduled **Workouts** (log deletion lives in **Statistics → Workout History**).
  - **Statistics:** Explore up to 10 years of sharded quarterly history (`overfit-history-YYYY-Q#.json`, max 40 files) with PR progression charts (max weight, Est. 1RM, volume), frequency bars, muscle-group volume, and per-session history deletion.
- **Color-coded quick weights + custom input.** Pick from the 5–90 lbs adjustable color-coded ranges (automatically converted to exact **KG** when KG is selected in **Settings**) or type any custom weight. Every weight chip displays its color band cleanly on the left rail for instant scanning mid-set.
- **Multi-workout daily history.** Performing multiple distinct workouts on the same day saves each workout separately (`YYYY-MM-DD#<workoutId>`) and aggregates overlapping exercises per day in Statistics, while redoing the same workout overwrites only that workout’s entry.
- **Google Drive sync & JSON backup.** Sync your plan and quarterly history privately through Drive’s `drive.appdata` folder, or export/import a portable `.json` backup inside **Settings**.
- **Automatic APK updates.** Sideloaded Android installs check GitHub Releases, verify the downloaded APK against `SHA256SUMS.txt`, and launch the installer directly from inside the app.
- **Declarative Exercise Image Engine.** Every exercise lives in a single JSON file under [`exercises/definitions/`](exercises/definitions/). A lightweight Docker engine renders standardized `512×512` WebP line-art illustrations (strictly 2 movement frames per exercise with realistic lean anatomy, true 3D bar-through-plate perspective, overhand/underhand/neutral grip differentiation, and automated geometry guardrails).

## Getting started

### Android

Download and install the [latest signed APK](https://github.com/Pexers/overfit/releases/latest/download/overfit.apk) from [GitHub Releases](https://github.com/Pexers/overfit/releases) (Android 8.0 or newer). Future releases update directly inside the app.

### Web

Open [pexers.github.io/overfit](https://pexers.github.io/overfit/) in any modern browser and install it as an offline-ready PWA.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the project structure, Docker workflow, exercise illustration authoring rules, and self-hosting setup.

## License

Released under the terms of [LICENSE](LICENSE).
