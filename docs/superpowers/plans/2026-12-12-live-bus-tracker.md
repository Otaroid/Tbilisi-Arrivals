# Live Bus Tracker Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tap a route in a stop's arrivals and see the next 3 buses of that route still heading to that stop, each as stops away and metres along the route, on a map with the route drawn.

**Architecture:** A pure domain function, `approachingBuses`, does all the geometry and ordering. It is fed by a `BusTrackerRepository` over five new TTC gateway calls. The route structure is cached per session; live positions are polled every 15 s. `:map` gains three generic pieces: polylines, marker labels and a fit-to-bounds camera. It still knows nothing about buses. A new `TRACK` screen, using the same MVI shape as `MapViewModel`, is opened from arrival rows on the board cards and in the map popup.

**Tech Stack:** Kotlin, Compose, osmdroid 6.1.20 (inside `:map` only), Ktor 3.5.1, kotlinx.serialization, JUnit4 + kotlinx-coroutines-test.

**Spec:** memory `live-bus-tracker-design.md` (grilling of 2026-12-12), restated:
1. Tap an arrival row (a route) in the map `StopPopup` or on a board `StopCard`. Both open one tracker screen on the map.
2. Follow every pattern of that route that contains the tapped stop. In practice that is one direction: each side of the road is its own stop id, and only termini are shared. Keep buses whose next stop comes at or before the tapped stop in that pattern's order. A bus whose next stop is past the tapped stop has passed and is discarded. Buses on the opposite trip are excluded. On a circular pattern, count to the next occurrence of the stop. Show the nearest 3.
3. Stops away: a bus whose next stop is the tapped stop reads `1 STOP`. Metres are measured along the route polyline.
4. Row copy: `#3864 · 4 STOPS · 1.2 KM · 6 MIN`. The time is the gateway's, paired by order with the nth realtime arrival of the route, and omitted when the counts mismatch.
5. Empty states: `NO BUS APPROACHING`. `NO LIVE POSITION` when the route has realtime arrivals but no positions.
6. Map: the route polyline in dim, the tapped stop as the selected pin, the other pattern stops as small dim dots, buses as the lit bus glyph (larger) labelled `1`/`2`/`3`. The camera fits from the farthest tracked bus to the stop.
7. Positions are polled every 15 s while visible. Route stops and polyline are cached per session.
8. Out of scope: the widget, tapping a bus in the list, a link from `GO`.

**Gateway facts (probed 2026-12-12):** base `https://transit.ttc.com.ge/pis-gateway/api`, header `X-Api-Key` (as today).
- `v2/stops/{stopId}/routes` returns `[{id, shortName, longName, color, mode}]`.
- `v3/routes/{routeId}` returns `{id, shortName, patterns:[{patternSuffix, directionId, headsign, ...}]}`.
- `v3/routes/{routeId}/stops?patternSuffix=1:01` returns the ordered `[{id, code, name, lat, lon}]`.
- `v3/routes/{routeId}/polylines?patternSuffixes=0:01,1:01` returns `{"0:01":{"encodedValue":"..."}}`. This is a Google encoded polyline at 1e5 precision. Verified: route 101's `1:01` polyline starts `sc~|F_t`qG`, which decodes to (41.61098, 44.90064), matching its first stop.
- `v3/routes/{routeId}/positions?patternSuffixes=0:01,1:01` returns `{"0:01":[{vehicleId:"1:3864", lat, lon, heading, nextStopId:"1:981"}], "1:01":[]}`.
- Arrival rows: whether they carry a vehicle id is **unknown** (all arrival lists were empty at night). The design does not depend on it.

## Global Constraints

- Build on branch `feat/osm-map-services` (unmerged; it carries the `:map` clip and tile changes). Branch `feat/live-bus-tracker` from it.
- No new dependencies. No DI framework: wire through `DefaultAppContainer`.
- osmdroid types stay inside `:map`. `./gradlew :app:dependencies --configuration debugCompileClasspath | grep osmdroid` must print nothing.
- The widget, `WidgetRefreshWorker`, alarms and `LeaveSessionService` never call any tracker code.
- Colours come only from `ArrivalsTheme.palette` (`text` = lit, `dim` = dim). No literals.
- Poll interval: `TRACK_POLL_MILLIS = 15_000L`, only while the screen is `RESUMED` (`repeatOnLifecycle`, as `MainRoute` does).
- `MAX_TRACKED_BUSES = 3`.
- Copy, uppercase as shown: `1 STOP` / `N STOPS`, metres `850 M` under 1 km else `1.2 KM` (one decimal), `#<vehicle number>` (the part after the `1:` feed prefix), `N MIN`, `NO BUS APPROACHING`, `NO LIVE POSITION`, row separator ` · `.
- Previews wrap in `PreviewBoard { }` and use samples from `PreviewSamples.kt`.

## Review Focus

1. **The route short name matches two routes at the stop** (e.g. bus `1` and metro `1`). Prefer `mode == "BUS"`; if still ambiguous, take the first route whose patterns contain the stop. Test: `route lookup prefers bus over metro with same short name` (Task 2).
2. **A bus position is off the polyline** (GPS drift, detour). Distance must still be non-negative and monotonic in stop order, never a crash. Test: `off-route bus still measures forward` (Task 1).
3. **`nextStopId` is not in the pattern** (stale or unknown id). That bus is dropped, not counted as 0 stops. Test: `unknown next stop is dropped` (Task 1).
4. **Position poll fails mid-session** (offline). Keep the last buses on screen marked stale rather than blanking to `NO BUS APPROACHING`. Test: `failed poll keeps last buses` (Task 4).
5. **Arrival count mismatch.** Times are omitted on every row, never shifted onto the wrong bus. Test: `times omitted when counts differ` (Task 4).

---

### Task 1: Pure tracking geometry

**Files:**
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/BusTracking.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/model/BusTrack.kt`
- Test: `app/src/test/java/otaroid/arrivals/widget/BusTrackingTest.kt`

**Interfaces:**
- Produces (models in `BusTrack.kt`):
  - `data class RoutePattern(val suffix: String, val stops: List<Stop>, val path: List<Coordinates>)`
  - `data class TrackedRoute(val routeId: String, val shortName: String, val patterns: List<RoutePattern>)`. Only the patterns containing the stop.
  - `data class VehiclePosition(val vehicleId: String, val coordinates: Coordinates, val nextStopId: String, val patternSuffix: String)`
  - `data class ApproachingBus(val vehicleId: String, val coordinates: Coordinates, val stopsAway: Int, val metersAway: Int, val waitMinutes: Int? = null)`
- Produces (functions in `BusTracking.kt`):
  - `fun decodePolyline(encoded: String): List<Coordinates>` (1e5)
  - `fun approachingBuses(route: TrackedRoute, positions: List<VehiclePosition>, stopId: String, limit: Int = MAX_TRACKED_BUSES): List<ApproachingBus>`, nearest first by `metersAway`, then `stopsAway`
  - `const val MAX_TRACKED_BUSES = 3`

- [ ] **Step 1: Write the failing tests.** Fixture: a straight east-west pattern of 5 stops `s0..s4`, 200 m apart along a 2-point-per-segment path, with the tapped stop `s3`.

```kotlin
@Test fun `decodes google polyline at 1e5`()             // decodePolyline("sc~|F_t`qGLu@l@}C") == [(41.61098,44.90064),(41.61091,44.90091),(41.61068,44.9017)]
@Test fun `next stop is ours reads one stop`()           // bus 50 m before s3, nextStopId s3 → stopsAway 1, metersAway in 45..55
@Test fun `counts stops and metres along route`()        // bus 50 m past s0, nextStopId s1 → stopsAway 3, metersAway in 545..555
@Test fun `passed bus is discarded`()                    // nextStopId s4 → empty
@Test fun `unknown next stop is dropped`()               // nextStopId "x" → empty
@Test fun `bus on other pattern is ignored`()            // patternSuffix not in route.patterns → empty
@Test fun `keeps nearest three`()                        // 4 approaching buses → 3, ordered by metersAway ascending
@Test fun `circular pattern counts to next occurrence`() // stops s0,s1,s2,s3,s0' (s3 appears once, path loops); bus nextStopId s1 → stopsAway 3
@Test fun `off-route bus still measures forward`()       // bus 80 m north of the path, nextStopId s2 → stopsAway 2, metersAway > 0
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.BusTrackingTest"`
Expected: FAIL, unresolved `approachingBuses`.

- [ ] **Step 3: Implement.** The distance algorithm (not determined by the tests alone):

```text
cumulative[i] = metres along path to vertex i (distanceTo between consecutive vertices)
along(point, fromOffset) = offset of point's projection onto the nearest path segment whose
    end offset >= fromOffset (flat local projection: lon scaled by cos(lat), as rankFrom does)
busOffset  = along(bus, from = along(stops[iNext - 1] or path start, 0))
stopOffset = along(stops[j], from = busOffset)       // j = first index >= iNext with id == stopId
metersAway = max(0, stopOffset - busOffset).roundToInt()
stopsAway  = j - iNext + 1
```

Anchoring the search at the previous stop's offset is what keeps a looping (circular) path from matching the wrong pass.

- [ ] **Step 4: Run tests.** Same command. Expected: PASS (9/9).

- [ ] **Step 5: Commit** `feat(track): geometry for buses approaching a stop`

---

### Task 2: Gateway calls and route cache

**Files:**
- Modify: `app/src/main/java/otaroid/arrivals/widget/data/remote/TtcApi.kt` (add calls; add `BASE_URL_V3 = "https://transit.ttc.com.ge/pis-gateway/api/v3"`)
- Create: `app/src/main/java/otaroid/arrivals/widget/data/remote/dto/TrackDtos.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/repository/BusTrackerRepository.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/data/repository/DefaultBusTrackerRepository.kt`
- Modify: `app/src/main/java/otaroid/arrivals/widget/di/AppContainer.kt`
- Modify: test fakes implementing `TtcApi` (`ArrivalsCacheTest.kt`, `StopsCacheTest.kt`): stub the new members with `error("unused")`
- Test: `app/src/test/java/otaroid/arrivals/widget/BusTrackerRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1 models, `decodePolyline`.
- Produces:
  - `TtcApi.stopRoutes(stopId: String): List<StopRouteDto>`, `route(routeId: String): RouteDetailDto`, `patternStops(routeId: String, suffix: String): List<StopDto>`, `polylines(routeId: String, suffixes: List<String>): Map<String, PolylineDto>`, `positions(routeId: String, suffixes: List<String>): Map<String, List<PositionDto>>`. Each takes `locale` the way the existing calls do. Suffixes are joined with `,`.
  - DTOs: `StopRouteDto(id, shortName, mode)`, `RouteDetailDto(id, shortName, patterns: List<PatternDto>)`, `PatternDto(patternSuffix)`, `PolylineDto(encodedValue)`, `PositionDto(vehicleId, lat, lon, nextStopId)`, all `@Serializable` with defaults for optional fields.
  - `interface BusTrackerRepository { suspend fun route(stopId: String, routeName: String): Result<TrackedRoute?>; suspend fun positions(route: TrackedRoute): Result<List<VehiclePosition>> }`. A null route means the stop has no such route.
  - `AppContainer.busTracker: BusTrackerRepository`

- [ ] **Step 1: Write the failing tests** (fake `TtcApi` counting calls)

```kotlin
@Test fun `route keeps only patterns containing the stop`()           // 2 patterns, stop in 1:01 only → patterns.map { it.suffix } == ["1:01"]
@Test fun `route lookup prefers bus over metro with same short name`() // stopRoutes = [metro "1", bus "1"] → routeId of the bus
@Test fun `route is cached per stop and name`()                       // route() twice → api.route called once
@Test fun `missing route name is null`()                              // shortName absent → success(null)
@Test fun `positions are flattened with their pattern`()              // {"1:01":[p]} → VehiclePosition(..., patternSuffix = "1:01")
@Test fun `position dto parses gateway json`()                        // decode {"vehicleId":"1:3864","lat":41.72,"lon":44.71,"heading":83.0,"nextStopId":"1:981"}
```

- [ ] **Step 2: Run to verify failure.** `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.BusTrackerRepositoryTest"`. Expected: FAIL.

- [ ] **Step 3: Implement.** `route()` calls `stopRoutes`, then `route`, then `patternStops` per pattern, then one `polylines` call for the kept suffixes. Cache the result in a `Mutex`-guarded `HashMap<String, TrackedRoute?>` keyed `"$stopId|$routeName"` for the process lifetime. Failures go through `safeCall` and are not cached.

- [ ] **Step 4: Run all unit tests.** `./gradlew testDebugUnitTest`. Expected: PASS.

- [ ] **Step 5: Commit** `feat(track): gateway route structure and live positions`

---

### Task 3: `:map` polylines, marker labels, fit-to-bounds

**Files:**
- Modify: `map/src/main/java/otaroid/arrivals/map/MapTypes.kt`
- Modify: `map/src/main/java/otaroid/arrivals/map/MarkerIcons.kt` (label baked into the icon; `MarkerStyle` gains `label`)
- Modify: `map/src/main/java/otaroid/arrivals/map/OpenStreetMap.kt`

**Interfaces:**
- Produces:
  - `data class MapPolyline(val id: String, val points: List<MapPosition>, val color: Color, val width: Dp)` (`@Immutable`)
  - `MapMarker(..., val label: String? = null)`. When non-null, the label is drawn centred under the glyph inside the plate, in the marker's colour. It is part of `MarkerStyle`, so `1`/`2`/`3` are three bitmaps.
  - `OpenStreetMap(..., polylines: List<MapPolyline> = emptyList(), fitBounds: MapViewportBounds? = null)`. Polylines are drawn above tiles and below markers. `fitBounds`, when non-null, is applied after first layout and again only when the value changes (like `camera`), via `zoomToBoundingBox(box, animated = true, borderSizeInPixels = 48dp)`. It wins over `camera` when both are given.

- [ ] **Step 1: Implement.** osmdroid `Polyline` overlays are kept in a `remember(mapView)` map by id and re-pointed (`setPoints`) only when their points change, the way `MarkerPool` treats markers. They are seated after `tapCatcher` and before the marker overlays in the `update` list.

- [ ] **Step 2: Build and check the boundary.** `./gradlew :app:assembleDebug && ./gradlew :app:dependencies --configuration debugCompileClasspath | grep osmdroid`. Expected: build OK, grep prints nothing.

- [ ] **Step 3: Commit** `feat(map): polylines, labelled markers and fit-to-bounds`

(Visual verification happens in Task 5 on the device. There is no unit seam here: it is all osmdroid drawing.)

---

### Task 4: Tracker state and polling

**Files:**
- Create: `app/src/main/java/otaroid/arrivals/widget/ui/track/TrackUiState.kt`, `TrackAction.kt`, `TrackViewModel.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/usecase/TrackBusesUseCase.kt`
- Test: `app/src/test/java/otaroid/arrivals/widget/TrackBusesTest.kt`

**Interfaces:**
- Consumes: `BusTrackerRepository` (Task 2), `approachingBuses` (Task 1), `ArrivalsRepository.arrivals(stopId, forceRefresh = true)`.
- Produces:
  - `sealed interface TrackResult { data class Buses(val route: TrackedRoute, val buses: List<ApproachingBus>) ; data class NoBusApproaching(val route: TrackedRoute); data class NoLivePosition(val route: TrackedRoute); data object UnknownRoute; data object Offline }`
  - `class TrackBusesUseCase(tracker: BusTrackerRepository, arrivals: ArrivalsRepository) { suspend operator fun invoke(stopId: String, routeName: String): TrackResult }`
  - `fun List<ApproachingBus>.withWaits(realtimeWaits: List<Int>, approachingCount: Int): List<ApproachingBus>` sets `waitMinutes` by index only when `realtimeWaits.size == approachingCount` (all approaching buses, before the limit of 3), else leaves them null.
  - `data class TrackUiState(val stopId: String, val stopName: String, val routeName: String, val result: TrackResult? = null, val isStale: Boolean = false)`
  - `TrackAction.Refresh`
  - `TrackViewModel(stopId: String, stopName: String, routeName: String, trackBuses: TrackBusesUseCase)` with a `Factory(stopId, stopName, routeName)`. A `Refresh` runs one job at a time (skipped while one is running). A result of `Offline` while a previous `Buses` is showing keeps it and sets `isStale = true`.

- [ ] **Step 1: Write the failing tests** (fake repository and arrivals)

```kotlin
@Test fun `realtime arrivals without positions is no live position`()
@Test fun `positions all passed is no bus approaching`()
@Test fun `nearest three with paired times`()        // 3 approaching, realtime waits [2, 7, 12] → waitMinutes 2, 7, 12
@Test fun `times omitted when counts differ`()       // 3 approaching, waits [2, 7] → all waitMinutes null
@Test fun `unknown route name`()                     // tracker.route → success(null) → UnknownRoute
@Test fun `failed poll keeps last buses`()           // VM: first Refresh Buses, second Offline → result still Buses, isStale true
```

- [ ] **Step 2: Run to verify failure.** `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.TrackBusesTest"`. Expected: FAIL.

- [ ] **Step 3: Implement.** Realtime waits are the route's arrivals with `isRealtime && waitMinutes != null`, matched on `routeName`, sorted ascending. An empty positions list plus non-empty realtime waits gives `NoLivePosition`. An empty `approachingBuses` otherwise gives `NoBusApproaching`. Any repository failure gives `Offline`.

- [ ] **Step 4: Run all unit tests.** `./gradlew testDebugUnitTest`. Expected: PASS.

- [ ] **Step 5: Commit** `feat(track): next three buses with paired gateway times`

---

### Task 5: Tracker screen and entry points

**Files:**
- Create: `app/src/main/java/otaroid/arrivals/widget/ui/track/TrackScreen.kt` (`TrackRoute`, `TrackScreen`, rows, previews)
- Create: `app/src/main/java/otaroid/arrivals/widget/ui/track/components/TrackMap.kt` (the adapter to `OpenStreetMap`, the one seam, like `StopMap.kt`)
- Create: `app/src/main/java/otaroid/arrivals/widget/ui/format/TrackFormat.kt` (`busRowLabel`)
- Modify: `app/src/main/java/otaroid/arrivals/widget/ui/main/components/ArrivalRows.kt` (`ArrivalsSection(arrivals, onArrivalClick: ((Arrival) -> Unit)? = null)`, row `clickable` only when non-null)
- Modify: `StopCard.kt`, `StopPopup.kt`, `MainScreen.kt` (`MainRoute(..., onTrack: (stopId, stopName, routeName) -> Unit)`), `MapScreen.kt` (`MapRoute(..., onTrack)`), `ui/AppRoot.kt` (`AppScreen.TRACK`, a saveable `TrackTarget` of three strings, back to the screen that opened it)
- Modify: `ui/preview/PreviewSamples.kt` (a `SampleTrackedRoute` and three `SampleApproachingBus`)
- Test: `app/src/test/java/otaroid/arrivals/widget/TrackFormatTest.kt`

**Interfaces:**
- Consumes: Task 3 `MapPolyline`, `MapMarker.label`, `fitBounds`; Task 4 `TrackViewModel`, `TrackUiState`.
- Produces: `fun busRowLabel(bus: ApproachingBus): String`.

- [ ] **Step 1: Write the failing format tests**

```kotlin
@Test fun `full row`()          // ApproachingBus("1:3864", c, 4, 1_240, 6) → "#3864 · 4 STOPS · 1.2 KM · 6 MIN"
@Test fun `one stop under km`() // stopsAway 1, metersAway 850, wait null → "#3864 · 1 STOP · 850 M"
```

- [ ] **Step 2: Run to verify failure, implement `busRowLabel`, run to pass.** `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.TrackFormatTest"`.

- [ ] **Step 3: Build the screen.**
  - Top bar: `← <routeName> TO <STOP NAME>`.
  - Map (top ~60%) with `TrackMap` drawing:
    - each pattern's path as a `MapPolyline` (`palette.dim`, 4.dp);
    - the other pattern stops as plain dots (`palette.dim`, 8.dp, no icon);
    - the tapped stop as `SelectedPinDiameter`-sized `ic_bus_pin` in `palette.text`;
    - buses as `ic_bus_pin` in `palette.text` at 36.dp with `label = "1"/"2"/"3"`.
  - `fitBounds` spans the tapped stop and the farthest bus. With no bus, it spans the tapped stop and the pattern's first stop.
  - The list below the map shows numbered rows `1  #3864 · 4 STOPS · 1.2 KM · 6 MIN`, or the empty-state line. A `STALE` caption shows when `isStale`.
  - The attribution line is kept.
  - Polling: `repeatOnLifecycle(RESUMED) { while (true) { onAction(Refresh); delay(TRACK_POLL_MILLIS) } }`.
  - Previews: `@BoardScreenPreview` for buses, no bus, and no live position, each in `PreviewBoard { }`.

- [ ] **Step 4: Device check.** `./gradlew :app:installDebug`. Tap a route row on a board card, then on the map popup.
  - Daytime: buses numbered on the map, matching the rows, with counts dropping as they approach.
  - If run when no buses are running: the route line, the stop dots, and `NO BUS APPROACHING` or `NO LIVE POSITION`.
  - Record which of the two was verified.
  - While buses run, log one raw `arrival-times` JSON to check whether rows carry a vehicle id. If they do, note it in the ledger for a follow-up (pairing by id).

- [ ] **Step 5: Run tests and lint.** `./gradlew testDebugUnitTest lintDebug`. Expected: PASS.

- [ ] **Step 6: Commit** `feat(track): live tracker screen from board and map arrivals`

---

### Task 6: Docs

- [ ] **Step 1: Add a `**Live bus tracker:**` paragraph to `CLAUDE.md`.** Cover: the endpoints above, `approachingBuses` (stops = next-stop index to stop index + 1; metres along the polyline anchored at the previous stop, for circular paths), the per-session route cache, 15 s polling only while resumed, pairing times by order and dropping them on a count mismatch, and the rule that it never runs from the widget, worker, alarms or session. Also replace the "unused, the obvious base for real tracking" sentence about live vehicle positions.

- [ ] **Step 2: Commit** `docs: live bus tracker`
