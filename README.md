<div align="center">

<h1><img src=".github/assets/logo.svg" alt="Overfit" width="211" height="64"></h1>

**Plan your week. Lift. Track ten years of progress.**

[![CI/CD](https://github.com/Pexers/overfit/actions/workflows/cicd.yml/badge.svg)](https://github.com/Pexers/overfit/actions/workflows/cicd.yml)
[![Release](https://img.shields.io/github/v/release/Pexers/overfit?label=APK)](https://github.com/Pexers/overfit/releases/latest)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-1F5E48?logo=android&logoColor=white)](#android)
[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-2E5B88?logo=kotlin&logoColor=white)](shared)

[**Open the web app**](https://pexers.github.io/overfit/) ·
[**Download APK**](https://github.com/Pexers/overfit/releases/latest/download/overfit.apk) ·
[Releases](https://github.com/Pexers/overfit/releases) ·
[Report a bug](https://github.com/Pexers/overfit/issues) ·
[Request a feature](https://github.com/Pexers/overfit/issues)

</div>

---

Overfit is a fast, distraction-free gym workout planner and 10-year personal
record tracker for **Android** and the **web**, powered by a shared Kotlin
Multiplatform core and synced directly through your own Google Drive.

- **Built for the gym floor.** Opens straight on today’s workout so you can
  start lifting in one tap, step cleanly through each exercise, and log sets
  with color-coded weights.
- **Private by design.** No accounts, no ads, no tracking, and no backend
  servers. Your plan and history live on your device and in your own Google
  Drive app folder.
- **Ten years of history, always fast.** Workouts are stored in compact
  quarterly shards (at most 40 files) with full JSON export/import backup at
  any time.

| Active workout | Statistics & PRs |
| :---: | :---: |
| <img src=".github/assets/train.png" alt="Active workout view in light and dark mode" width="400"> | <img src=".github/assets/web.png" alt="Web app showing personal record progression and quarterly history statistics" width="455"> |
| *Step through every exercise in light or dark mode with two-frame form guides.* | *Ten years of quarterly history, personal records, and progression charts.* |

## Table of contents

- [Features](#features)
- [Getting started](#getting-started)
- [How it works](#how-it-works)
- [Contributing](#contributing)
- [License](#license)

## Features

- **Three focused menus: Plan, Train, Statistics.**
  - **Plan:** Build reusable saved workouts with body-part categories (`Chest`, `Back`, `Shoulders`, `Arms`, `Legs`, `Core`), grouped exercise variations (e.g. bench angles), sets, reps, and color-coded weights, then assign any workout to one or more weekdays.
  - **Train (default tab):** Opens on today’s highlighted weekday so you can start lifting immediately. Starting a workout locks navigation until you finish or discard it, with an optional elapsed timer and per-exercise two-frame illustrations.
  - **Statistics:** Explore up to 10 years of sharded quarterly history with PR progression charts (max weight, Est. 1RM, volume), weekly frequency bars, muscle-group volume, and per-session history deletion.
- **Light & Dark appearance + KG / LBS.** Defaults to your device’s current theme and lets you switch between light and dark mode with a single tap in **Settings**, alongside **KG** and **LBS** weight units.
- **Color-coded quick weights + custom input.** Pick from the 5–90 lbs adjustable color-coded ranges (automatically converted to exact **KG** when KG is selected) or type any custom weight. Every weight chip shows its color band on the left rail for instant scanning mid-set.
- **Multi-workout daily history.** Performing multiple distinct workouts on the same day saves each workout separately (`YYYY-MM-DD#<workoutId>`) and aggregates overlapping exercises in Statistics, while redoing the same workout overwrites only that workout’s entry.
- **Google Drive sync & JSON backup.** Sync your plan and quarterly history privately through Drive’s `drive.appdata` folder, or export/import a portable `.json` backup inside **Settings**.
- **Automatic APK updates.** Sideloaded Android installs check GitHub Releases, verify the downloaded APK against `SHA256SUMS.txt`, and launch the installer directly from inside the app.
- **Works offline.** The web app is an installable PWA, and both apps work completely offline with zero account requirement.

## Getting started

### Android

Download and install the [latest signed APK](https://github.com/Pexers/overfit/releases/latest/download/overfit.apk)
from [GitHub Releases](https://github.com/Pexers/overfit/releases) (Android 8.0 or newer).
Future releases update directly inside the app.

### Web

Open [pexers.github.io/overfit](https://pexers.github.io/overfit/) in any
modern browser and install it from the address bar as an offline-ready PWA.

## How it works

### Sync & 10-year history

Your weekly workouts and settings live in `overfit.json`, while completed
sessions are sharded into one small file per quarter
(`overfit-history-YYYY-Q#.json`, up to 40 quarters / 10 years) inside a hidden
Google Drive `appDataFolder` that only Overfit can see. Edits merge by
timestamp across devices, and only touched quarters are uploaded.

### Exercise Image Engine

Every exercise is defined in a single JSON file under
[`exercises/definitions/`](exercises/definitions/). A lightweight Docker
engine renders standardized `512×512` WebP line-art illustrations — strictly
two movement frames per exercise with realistic anatomy, movement arrows, and
automated geometry guardrails — shared identically by both Android and the web.

## Contributing

Issues and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md)
for the project structure, Docker workflow, exercise illustration authoring
rules, and self-hosting setup.

## License

Released under the [Apache License 2.0](LICENSE).

Made by [Pexers](https://github.com/Pexers). If Overfit helps your training,
consider giving it a ⭐.
