# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Tbilisi Arrivals (package `otaroid.arrivals.widget`) is a single-module Android app for real-time Tbilisi bus arrivals. Its core feature is a BART-style home-screen **widget** (amber LED text on black) showing arrivals for favorited stops; the launcher activity exists mainly to discover nearby stops and star them. Data comes from the unofficial TTC transit gateway (see `data/Ttc.kt`).

## Commands

```bash
./gradlew assembleDebug              # build debug APK
./gradlew installDebug               # build + install on connected device/emulator
./gradlew test                       # all JVM unit tests
./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.ExampleUnitTest"   # single unit test class
./gradlew connectedAndroidTest       # instrumented tests (needs device/emulator)
./gradlew lint                       # Android lint
```

## Build setup — non-obvious

- **AGP 9.3 with built-in Kotlin.** There is no `kotlin("android")` / `kotlin-android` plugin. The only plugins are `android-application`, `kotlin-compose`, and `kotlin-serialization` (see `gradle/libs.versions.toml` + `app/build.gradle.kts`). Do not add the standalone Kotlin Android plugin.
- `compileSdk 37`, `minSdk 26`, `targetSdk 36`. All dependency versions live in the version catalog (`libs.versions.toml`) — edit there, not inline.
- R8/minification is **disabled** even in release (`buildTypes.release.optimization.enable = false`). Gradle configuration cache is on.
- No DI framework. Do not introduce Koin/Hilt — see below.

## Architecture

**Manual service locator.** `Graph` (in `ArrivalsApp.kt`) is a `@Volatile` object holding the app context and lazily building the three singletons: `FavoritesRepository`, `SnapshotStore`, `StopsRepository`. `Graph.init(context)` is called from `ArrivalsApp.onCreate` **and defensively from every widget/worker entry point** (`ArrivalsWidget.provideGlance`, `WidgetRefreshWorker.doWork`, `MainActivity.onCreate`) because the widget can wake the process. `init` is idempotent. There is no DI container by design; wire new singletons through `Graph`.

**Layers** (all under `app/src/main/java/otaroid/arrivals/widget/`):
- `data/Ttc.kt` — `TtcApi` Ktor client (OkHttp engine, hardcoded public `X-Api-Key`). `BusStop`, `Arrival` DTOs. `Arrival.minutes` / `minutesLabel()` extensions turn realtime-or-scheduled minutes into the board string (`DUE` / `N MIN` / `--`).
- `data/StopsRepository.kt` — fetches the full stop list, caches it to `cacheDir/stops.json` for 24h plus an in-memory copy; `nearby(lat, lon)` sorts by `haversineMeters`.
- `data/Stores.kt` — Preferences DataStore (`"arrivals"`), everything stored as JSON strings. `FavoritesRepository.favorites` is a `Flow`; `SnapshotStore` persists the `WidgetSnapshot` the widget renders.
- `ui/` — `MainActivity` (Compose) + `MainViewModel` (MVI-style single `UiState` `StateFlow`, updated via `_state.update`). Per-stop arrival fetches fan out under a `Semaphore(6)`.
- `widget/` — `ArrivalsWidget` (Glance) + `ArrivalsWidgetReceiver` + `WidgetRefreshWorker` (WorkManager).

**Data flow (the key design):** the widget never fetches network data. `WidgetRefreshWorker` fetches arrivals for all favorites, writes a single `WidgetSnapshot` to DataStore via `SnapshotStore`, then calls `updateAll`. `ArrivalsWidget` only collects the snapshot `Flow` and renders it. The worker is scheduled periodically (15 min, `KEEP`) when the first widget is added, and `refreshNow` (one-shot, `REPLACE`) is triggered on widget update, manual refresh tap, and **any favorite toggle** in the app. Keep this direction: UI/worker → DataStore snapshot → widget.

**Nullability convention:** in `StopBoard`/`Arrival` lists, `arrivals == null` means *the fetch failed* and is rendered distinctly ("NO DATA") from an empty list ("NO ARRIVALS"). Preserve this distinction when touching arrival plumbing.

**Location:** `MainViewModel` uses FusedLocationProvider; on permission denial or failure it falls back to `TBILISI_CENTER` (Liberty Square) and sets `usingFallbackLocation`.

**One activity, two roles:** `MainActivity` is both the launcher activity and the widget's `APPWIDGET_CONFIGURE` target. When launched for configuration it reports `RESULT_OK` immediately (the widget renders the shared favorites list — there is no per-widget config).

## Visual convention

Both app and widget use the same "transit board" palette: amber (`0xFFFFB300`) / dim amber (`0xFFFFB300` dimmed to `0xFF8F6A00`) monospace text on black, uppercased labels. Each surface defines these colors locally (`MainActivity.kt`, `ArrivalsWidget.kt`) — they are not shared constants.
