# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Tbilisi Arrivals (package `otaroid.arrivals.widget`) is a single-module Android app for real-time Tbilisi bus arrivals. Its core feature is a BART-style home-screen **widget** (LED text on black, amber by default) showing arrivals for favorited stops; the launcher activity exists mainly to discover nearby stops and star them. Data comes from the unofficial TTC transit gateway (see `data/Ttc.kt`).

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

**Data flow (the key design):** the widget never fetches network data. `WidgetRefreshWorker` fetches arrivals for all favorites, writes a single `WidgetSnapshot` to DataStore via `SnapshotStore`, then calls `updateAll`. `ArrivalsWidget` only collects the snapshot `Flow` and renders it. The worker is scheduled periodically at the rider's `RefreshInterval` (15/30/60 min, `UPDATE`) when the first widget is added, and `refreshNow` (one-shot, `REPLACE`) is triggered on widget update, manual refresh tap, and **any favorite toggle** in the app. `updatePeriodMillis` is deliberately `0` in `arrivals_widget_info.xml` so the system's own 30-minute update cannot outvote that interval. Keep this direction: UI/worker → DataStore snapshot → widget.

**Which stop the widget shows:** the snapshot holds up to **three** boards — the three nearest favorites (`MAX_RANKED_BOARDS` in `BuildWidgetSnapshotUseCase`) when there is a fix, every favorite unranked when there is not — and the widget draws **one at a time**, with a `» NEXT n/N` footer tap that moves on to the next. Past the nearest, a favorite only earns a board if it is within `REACH_METERS` (1024 m) of the fix (`withinReach`): a stop the rider is nowhere near is not one they are about to toggle to, so when nothing else is close the snapshot carries the nearest favorite alone and the `» NEXT` tap disappears with it (`BoardFooter` offers it only when `total > 1`). The nearest is kept whatever its distance — far from everything is still a place to stand and wait. The pick lives in `WidgetSelectionRepository` as a **stop id, not a position**, so it survives a refresh that reorders the boards, and a pick that has dropped off the snapshot reads as the first board (`List<StopBoard>.selectedIndex`). `ToggleStopAction` → `AdvanceWidgetStopUseCase` writes the next id and calls `updateAll` — a redraw of boards already in hand, **never** a fetch; that is why the worker fetches all three up front. Both toggle rules (`selectedIndex`, `stopAfter`) live beside the model so the renderer and the action cannot disagree. The widget's other taps: `⟳ REFRESH` (the only one that fetches), and the **header title**, which opens `MainActivity` — the way in from a board that has favorites, since the "no favorite stops" prompt disappears the moment it has been used.

**The one non-Glance cell:** the widget's elapsed counter (`ElapsedClock` in `BoardContent.kt`) is an Android `Chronometer` in `res/layout/widget_elapsed_clock.xml`, inflated through `AndroidRemoteViews`. The widget is only redrawn every 15–60 minutes, so a `MM:SS` painted as Glance text would be wrong a second after it was drawn; a `Chronometer` is ticked by whoever hosts it, so the launcher keeps it honest for free — no wakeups, and the "widget never fetches" rule is untouched. Its base is on `elapsedRealtime` (the same clock in the launcher's process, and self-cancelling across a reboot). Two things it must keep: `GlanceModifier.wrapContentWidth()` is **not optional** — from API 33 Glance sizes a view only from its `WidthModifier`, so without one the frame around the RemoteViews keeps its own layout's width and eats the whole header row; and Glance's `ColorProvider` does not reach a view inflated this way, so `WidgetBoardStyles.dimTint` carries the dim colour a second time as a `BoardTint` — an argb for a fixed theme, a **resource id** for `WALLPAPER`, passed via `RemoteViews.setColorStateList` so the launcher still resolves the accent itself.

**Settings:** `SettingsRepository` stores an `AppSettings` (refresh interval + `BoardTheme` + `UpdatedAtDisplay`) as one JSON value in the same DataStore, so it must be `distinctUntilChanged` — favorite and snapshot writes re-emit on that store too. The stored JSON key for the theme is still `widgetTheme` (`@SerialName`), from when it only coloured the widget; keep it so choices already on disk survive. Every value is stored **by name, not ordinal**, and an unknown one falls back to its own default without dragging the others down (`AppSettingsEntity.toDomain`). The two purely visual settings — theme and `UpdatedAtDisplay` — go through `SettingsViewModel.redrawingWidget`: write, then `WidgetUpdater.updateAll()`, on `applicationScope`, never a fetch.

**Header clock (`UpdatedAtDisplay`):** the cell in the board's top right corner is either the wall clock of the last fetch (`UPD 14:32` in the app, `14:32` on the widget) or a live `MM:SS` counter since it, unlabelled on both — the cell moving is what tells a counter from a clock. `formatElapsed` in `ui/format/BoardFormat.kt` deliberately mirrors `DateUtils.formatElapsedTime` — `MM:SS`, then `H:MM:SS` past the hour — because that is what the widget's `Chronometer` prints with no format of its own, and the two surfaces must not read differently at the same moment. In the app the cell is a per-second `LaunchedEffect` composed **only** in `ELAPSED` mode (and frozen under `LocalInspectionMode`, since a preview cannot count real time).

**Theming (both surfaces, no shared state):** one `BoardTheme` → one `BoardPalette` (`theme.paletteIn(context)`), applied twice. The context is not optional: `BoardTheme.WALLPAPER` is not a colour of its own but the device's Material You accents.
- *App*: `AppRoot` collects the theme and wraps everything in `ArrivalsTheme(palette)`, which provides `BoardPalette` + `BoardStyles` as **static** composition locals. Every composable reads `ArrivalsTheme.palette` / `ArrivalsTheme.styles` — never `BoardColors.Amber` or a locally built `BoardStyles`, or it will not follow a theme change. `AppRoot` holds the board back until DataStore answers, so a non-amber rider gets no amber flash on cold start.
- *Widget*: `ArrivalsWidget` builds `widgetBoardStyles(theme, context)` (Glance has its own text stack) from the same flow.
- A theme change writes the setting, which recolours the app on its own, then calls `WidgetUpdater.updateAll()` for the widget — a redraw of the snapshot it already holds, **not** a network refresh. That runs on `applicationScope`, not `viewModelScope`: the rider's next move is usually to leave for the home screen, and a scope dying with the activity would take the redraw with it.

**Wallpaper theme:** `WallpaperAccents` (in `BoardPalette.kt`) names the two system accents the board borrows — `system_accent1_200` lit, `system_accent1_600` dim, the tones Android itself puts on a dark surface. Android 12+ only: `BoardTheme.isAvailable` gates the settings row *and* the stored value on read (`AppSettingsEntity.toDomain`), so a backup restored onto an older phone reads as amber. The app resolves the accents to `Color`s; the widget passes the **resource ids** to Glance so the launcher resolves them at inflation and a new wallpaper recolours the widget without waiting for a refresh. That provider is `@RestrictTo` in Glance and is suppressed deliberately at the one call site — see the comment there before changing it.

`BoardColors` keeps only what no theme changes — `Black`, `Panel`, `GridLine`, `Alert` — plus the amber pair `AmberPalette` is built from.

**Previews:** `@Preview` functions live in the same file as the composable they preview (private, and private composables can only be reached that way), over the shared pieces in `ui/preview/`. Every one wraps its content in `PreviewBoard { }` — composables read colours and type from `ArrivalsTheme`, so an unwrapped preview renders in Material's defaults, not board type. Pick the annotation by shape, since each carries the sizing that shape needs: `@BoardPreview` (component, wrap height), `@BoardListPreview` (bounded — a `LazyColumn` given unbounded height collapses), `@BoardDialogPreview`, `@BoardScreenPreview` (system bars, so edge-to-edge padding is visible). Sample data is fixed and lives only in `PreviewSamples.kt`; add cases there rather than inlining a stop at a call site. `MainScreenThemePreview` and the specimens in `BoardSpecimens.kt` sweep `BoardThemeProvider`, which is what catches a composable holding an amber of its own. The widget previews at the bottom of `BoardContent.kt` use Glance's own experimental `androidx.glance.preview.Preview` — a different annotation and a different renderer.

**Nullability convention:** in `StopBoard`/`Arrival` lists, `arrivals == null` means *the fetch failed* and is rendered distinctly ("NO DATA") from an empty list ("NO ARRIVALS"). Preserve this distinction when touching arrival plumbing.

**Location:** `MainViewModel` uses FusedLocationProvider; on permission denial or failure it falls back to `TBILISI_CENTER` (Liberty Square) and sets `usingFallbackLocation`.

**One activity, two roles:** `MainActivity` is both the launcher activity and the widget's `APPWIDGET_CONFIGURE` target. When launched for configuration it reports `RESULT_OK` immediately (the widget renders the shared favorites list — there is no per-widget config).

## Visual convention

Both app and widget are the same "transit board": a lit colour for what matters, a dim one for everything the eye should skip, on black, uppercased labels throughout. Amber (`0xFFFFB300` / `0xFF8F6A00`) is the default; the rider can pick green, ice, red or the wallpaper's own accents in settings and both surfaces follow. The app uses the Doto dot-matrix face, the widget monospace — Glance cannot load custom fonts. Colours come from the palette (see **Theming** above), never from a literal at the call site.
