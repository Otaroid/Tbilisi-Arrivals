# OSM-Only Map Services Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Serve every map service from openstreetmap.org infrastructure: standard OSM tiles, Nominatim address search for Ask, and OSRM foot routing for walk times. A timed walk always beats a routed one, and a routed one beats the estimate.

**Architecture:** The tile swap stays inside `:map` (`TileSources.kt`, `OsmdroidConfig.kt`, `OpenStreetMap.kt`). Nominatim and OSRM sit behind one new `OsmApi` in `data/remote/`, with its own Ktor client and no TTC API key. That API is exposed to the domain as `GeocoderRepository` and `WalkRouterRepository`. Routed walks are fetched once per (place, stop) by `RefreshRoutedWalksUseCase` from `keepTripsArmed`, and stored in `PlacesRepository`. `ResolveWalkUseCase` reads them; the widget worker, alarms and `LeaveSessionService` never fetch a route.

**Tech Stack:** Kotlin, osmdroid 6.1.20, Ktor 3.5.1 (OkHttp), kotlinx.serialization, Preferences DataStore, JUnit4.

**Spec:** Grilling decisions of 2026-12-12, recorded in memory `osm-only-map-services.md`, restated here:
1. Tiles: standard style from `tile.openstreetmap.org`. CARTO is removed. The credit line is `© OPENSTREETMAP CONTRIBUTORS`. No `@2x`. The 128 MB cache stays in `cacheDir`, and so does the User-Agent.
2. `invertTiles = true` always. No light-map option.
3. OSM's baked-in bus-stop glyphs are accepted. Our pin is sized to cover them at street zoom.
4. Ask tries saved places, then stop names. Only when both miss does it fall back to Nominatim (`nominatim.openstreetmap.org`), limited to Tbilisi (`viewbox` + `bounded=1`, `accept-language=ka,en`). One request per query, no autocomplete.
5. Walk router: OSRM foot profile at `routing.openstreetmap.de`.
6. Walk priority: timed median ALWAYS first, then OSM-routed, then straight line × 1.3. The source is labelled `TIMED` / `ROUTED` / `EST`.
7. Routes are fetched once per (place, stop) for favorites within `TRIP_REACH_METERS`. They are refetched only when the stop's position moves (a place's position cannot change; it can only be removed and re-added). The worker, alarms and `LeaveSessionService` only read the stored value.
8. Trip walks: timed median, else the planner's walk leg. This already works (`PlanTripUseCase` → `bestPlan`), so nothing changes.
9. Unchanged: the TTC planner and `play-services-location`.

## Global Constraints

- No new dependencies. Ktor, kotlinx.serialization and osmdroid are already in `gradle/libs.versions.toml`.
- No DI framework. Wire through `DefaultAppContainer` (`di/AppContainer.kt`).
- osmdroid types stay inside `:map`. Check with `./gradlew :app:dependencies --configuration debugCompileClasspath | grep osmdroid`, which must find nothing.
- OSM-hosted services (tiles, Nominatim, OSRM) get the User-Agent `otaroid.arrivals.widget/<versionName>`. Tiles keep `context.packageName` as osmdroid's agent.
- Tile download threads: **2** (the OSM tile usage policy's maximum).
- Nominatim: at most 1 request per second, never on keystroke. Ask is submit-only, so it already complies.
- Tbilisi bounding box for Nominatim: `viewbox=44.65,41.85,45.05,41.60` (lon1,lat1,lon2,lat2), `bounded=1`.
- Copy: walk source labels `TIMED`, `ROUTED`, `EST`. Credit `© OPENSTREETMAP CONTRIBUTORS`.
- The widget worker, `TripAlarmReceiver`/`TripAlerts`, and `LeaveSessionService` must not call `OsmApi`.
- Persisted JSON is stored by name, not ordinal, under a new key. Existing keys are untouched.

## Review Focus

1. **OSRM down or offline when a favorite is added.** Nothing is stored, the walk reads `EST`, and the next `keepTripsArmed` emission (including the next process start) retries. Test: `refresh skips failed pair and stores the rest` (Task 4).
2. **A timed walk exists and a routed walk exists too.** The timed walk wins and reads `TIMED`. Test: `timed walk beats routed` (Task 5).
3. **The stop list moves a stop after its route was stored.** The route is refetched, not served stale. Test: `refresh refetches when stop moved` (Task 4).
4. **Nominatim returns nothing inside Tbilisi, or fails.** Ask shows `UnknownPlace` (no result) or `Offline` (failure), as it does today, and never plans to a point outside the box. Tests: `nominatim miss is unknown place`, `nominatim failure is offline` (Task 6).
5. **A place is removed.** Its routed walks go with it, like its timings. Test: `remove drops routed walks` is covered by code review only (`DefaultPlacesRepository` needs a real DataStore). Verify by reading the `remove` diff.

---

### Task 1: Standard OSM tiles, inverted

**Files:**
- Modify: `map/src/main/java/otaroid/arrivals/map/TileSources.kt` (replace whole file)
- Modify: `map/src/main/java/otaroid/arrivals/map/OsmdroidConfig.kt` (`TILE_DOWNLOAD_THREADS` and its comment)
- Modify: `map/src/main/java/otaroid/arrivals/map/OpenStreetMap.kt:68-82` (`invertTiles` default and KDoc, and whichever line references `CartoDarkMatter`)
- Modify: `app/src/main/java/otaroid/arrivals/widget/ui/map/MapScreen.kt:160-170` (credit and KDoc)
- Modify: `app/src/main/java/otaroid/arrivals/widget/ui/map/components/StopMap.kt:32-35` (pin diameters, only if Step 4 shows uncovered glyphs)
- Modify: `CLAUDE.md` (the **Map** section bullets about CARTO, `RETINA` and inversion)

**Interfaces:**
- Produces: `val OsmStandard: OnlineTileSourceBase` in `TileSources.kt`, replacing `CartoDarkMatter`. `OpenStreetMap(..., invertTiles: Boolean = true)`.

- [ ] **Step 1: Replace `CartoDarkMatter` with `OsmStandard`**

`XYTileSource("osm-standard", 0, 19, 256, ".png", arrayOf("https://tile.openstreetmap.org/"), "© OpenStreetMap contributors")`. Delete `RETINA`, `TILE_SIZE`, `TILE_SUFFIX`, `RESOLUTION_TAG` and `CARTO_HOSTS`. Rewrite the KDoc to explain three things: standard style is chosen for openstreetmap.org-only hosting; its labels are near-black, so inversion makes them legible; its bus-stop glyphs are baked in and our pins cover them.

- [ ] **Step 2: Set `TILE_DOWNLOAD_THREADS = 2`. Default `invertTiles` to `true` and update its KDoc. Point every `CartoDarkMatter` reference at `OsmStandard`.**

Run: `grep -rn "Carto\|CARTO\|cartocdn" map app CLAUDE.md`
Expected: only the CLAUDE.md lines rewritten in Step 3, and those describe the history ("CARTO was dropped").

- [ ] **Step 3: Change the `MapScreen` credit to `"© OPENSTREETMAP CONTRIBUTORS"`, fix its KDoc, and update the CLAUDE.md Map section**

In CLAUDE.md, replace the CARTO/`RETINA` bullets with the standard style, permanent inversion, 2 download threads per the OSM tile policy, and the accepted glyph overlap.

- [ ] **Step 4: Build, install and look at street zoom**

Run: `./gradlew :app:installDebug` and open the map (`⌖`). Screenshot at `BOARD_ZOOM` and one zoom deeper.
Expected: dark inverted map with legible white street names; the `© OPENSTREETMAP CONTRIBUTORS` credit is visible. If OSM's stop glyph shows beside our pins, set `PinDiameter = 24.dp` and `SelectedPinDiameter = 32.dp` and re-check.

- [ ] **Step 5: Check the dependency boundary and run tests**

Run: `./gradlew :app:dependencies --configuration debugCompileClasspath | grep osmdroid; ./gradlew test`
Expected: grep prints nothing; tests PASS.

- [ ] **Step 6: Commit**

```bash
git add map app/src/main/java/otaroid/arrivals/widget/ui/map CLAUDE.md
git commit -m "feat(map): standard OpenStreetMap tiles, inverted for the board"
```

---

### Task 2: `OsmApi` for Nominatim and OSRM

**Files:**
- Create: `app/src/main/java/otaroid/arrivals/widget/data/remote/OsmApi.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/data/remote/OsmHttpClient.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/data/remote/dto/OsmDtos.kt`
- Test: `app/src/test/java/otaroid/arrivals/widget/OsmDtosTest.kt`

**Interfaces:**
- Produces:
  - `interface OsmApi { suspend fun search(query: String): List<NominatimPlaceDto>; suspend fun walkRoute(from: Coordinates, to: Coordinates): OsrmRouteResponseDto }`
  - `class KtorOsmApi(private val client: HttpClient) : OsmApi`
  - `fun createOsmHttpClient(userAgent: String): HttpClient`. Same OkHttp, ContentNegotiation and HttpTimeout setup as `createTtcHttpClient`, with `header(HttpHeaders.UserAgent, userAgent)` and **no** `X-Api-Key`.
  - `@Serializable data class NominatimPlaceDto(val lat: String, val lon: String, val name: String = "", @SerialName("display_name") val displayName: String = "")`
  - `@Serializable data class OsrmRouteResponseDto(val code: String, val routes: List<OsrmRouteDto> = emptyList())`, `@Serializable data class OsrmRouteDto(val duration: Double)`
  - `fun NominatimPlaceDto.coordinates(): Coordinates?` (null when lat/lon don't parse)
  - `fun OsrmRouteResponseDto.walkSeconds(): Int?` (null unless `code == "Ok"` and a route exists; else `routes[0].duration.roundToInt()`)

- [ ] **Step 1: Write the failing tests**

```kotlin
class OsmDtosTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun `nominatim result parses to coordinates`() {
        val dto = json.decodeFromString<List<NominatimPlaceDto>>(
            """[{"lat":"41.7105","lon":"44.7570","name":"Vake Park","display_name":"Vake Park, Tbilisi","osm_id":1}]""",
        ).single()
        assertEquals(Coordinates(41.7105, 44.7570), dto.coordinates())
        assertEquals("Vake Park", dto.name)
    }

    @Test fun `garbled nominatim coordinates are null`() {
        assertNull(NominatimPlaceDto(lat = "x", lon = "44.7").coordinates())
    }

    @Test fun `osrm ok route gives rounded seconds`() {
        val dto = json.decodeFromString<OsrmRouteResponseDto>("""{"code":"Ok","routes":[{"duration":412.6,"distance":530}]}""")
        assertEquals(413, dto.walkSeconds())
    }

    @Test fun `osrm without a route is null`() {
        assertNull(json.decodeFromString<OsrmRouteResponseDto>("""{"code":"NoRoute"}""").walkSeconds())
    }
}
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.OsmDtosTest"`
Expected: FAIL, compile errors on the missing DTOs.

- [ ] **Step 3: Implement DTOs, `createOsmHttpClient` and `KtorOsmApi`**

- `search`: `GET https://nominatim.openstreetmap.org/search` with `q`, `format=jsonv2`, `limit=1`, `viewbox=44.65,41.85,45.05,41.60`, `bounded=1`, `accept-language=ka,en`.
- `walkRoute`: `GET https://routing.openstreetmap.de/routed-foot/route/v1/foot/{fromLon},{fromLat};{toLon},{toLat}` with `overview=false`. Note the lon,lat order.

- [ ] **Step 4: Run tests**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.OsmDtosTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/otaroid/arrivals/widget/data/remote app/src/test/java/otaroid/arrivals/widget/OsmDtosTest.kt
git commit -m "feat(data): Nominatim and OSRM foot client"
```

---

### Task 3: Store routed walks

**Files:**
- Modify: `app/src/main/java/otaroid/arrivals/widget/domain/repository/PlacesRepository.kt`
- Modify: `app/src/main/java/otaroid/arrivals/widget/data/repository/DefaultPlacesRepository.kt`
- Modify: `app/src/test/java/otaroid/arrivals/widget/WidgetStopToggleTest.kt:189` (`NoPlaces` fake)

**Interfaces:**
- Produces:
  - `data class RoutedWalk(val seconds: Int, val stop: Coordinates)` in `PlacesRepository.kt`. `stop` is the stop position the route was fetched for, so a moved stop can be detected.
  - `PlacesRepository.routedWalks: Flow<Map<String, RoutedWalk>>`, keyed by `walkKey(placeId, stopId)`
  - `suspend fun PlacesRepository.saveRoutedWalk(placeId: String, stopId: String, walk: RoutedWalk)`

- [ ] **Step 1: Add the members**

New DataStore key `stringPreferencesKey("routedWalks")`, with `@Serializable private data class RoutedWalkEntity(val seconds: Int, val lat: Double, val lon: Double)`, read and written like `walks()`. `remove(placeId)` also drops `"$placeId|"`-prefixed routed walks. `NoPlaces` gets `routedWalks = MutableStateFlow(emptyMap())` and a no-op `saveRoutedWalk`.

- [ ] **Step 2: Compile and run tests**

Run: `./gradlew testDebugUnitTest`
Expected: PASS (no behaviour change yet).

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/otaroid/arrivals/widget/domain/repository/PlacesRepository.kt app/src/main/java/otaroid/arrivals/widget/data/repository/DefaultPlacesRepository.kt app/src/test
git commit -m "feat(data): persist OSM-routed walks per place and stop"
```

---

### Task 4: Fetch routed walks off the critical path

**Files:**
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/repository/WalkRouterRepository.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/data/repository/OsmWalkRouterRepository.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/usecase/RefreshRoutedWalksUseCase.kt`
- Modify: `app/src/main/java/otaroid/arrivals/widget/di/AppContainer.kt` (add `osmApi`, `walkRouter`, `refreshRoutedWalks`)
- Modify: `app/src/main/java/otaroid/arrivals/widget/ArrivalsApp.kt:26-41` (`keepTripsArmed`)
- Test: `app/src/test/java/otaroid/arrivals/widget/RoutedWalksTest.kt`

**Interfaces:**
- Consumes: `OsmApi.walkRoute`, `OsrmRouteResponseDto.walkSeconds()` (Task 2); `routedWalks`, `saveRoutedWalk`, `RoutedWalk` (Task 3).
- Produces:
  - `interface WalkRouterRepository { suspend fun walkSeconds(from: Coordinates, to: Coordinates): Result<Int> }`. A null `walkSeconds()` is a failure.
  - `class RefreshRoutedWalksUseCase(places: PlacesRepository, favorites: FavoritesRepository, stops: StopsRepository, router: WalkRouterRepository) { suspend operator fun invoke() }`
  - `AppContainer.refreshRoutedWalks: RefreshRoutedWalksUseCase`

- [ ] **Step 1: Write the failing tests** (fakes in the test file, in the style of `WidgetStopToggleTest`)

```kotlin
@Test fun `refresh routes favorites within reach only`()        // place P; fav A at 400 m, fav B at 2 km → router called for A only; saved key walkKey(P, A)
@Test fun `refresh skips pairs already routed`()                // stored RoutedWalk for (P, A) at A's position → router not called
@Test fun `refresh refetches when stop moved`()                 // stored RoutedWalk for (P, A) at a position 50 m off → router called, new value saved
@Test fun `refresh skips failed pair and stores the rest`()     // router fails for A, returns 300 for C → only (P, C) saved, no throw
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.RoutedWalksTest"`
Expected: FAIL, unresolved `RefreshRoutedWalksUseCase`.

- [ ] **Step 3: Implement**

For each place, and each favorite whose stop is within `TRIP_REACH_METERS` of it, route the pair when no `RoutedWalk` is stored or the stored `stop` differs from the stop's current coordinates. Call the router sequentially (one request in flight, to be polite to FOSSGIS). A failure leaves that pair unstored. Ignore watched stops: trips use the planner's walk leg (spec 8).

In `keepTripsArmed`'s `collect`, after `WalkGeofences.register`, call `container.refreshRoutedWalks()`. It runs on `applicationScope`, never in the worker. Mark the stop-moved check: `// shortcut: exact coordinate equality, upgrade to a distance threshold if the stop list jitters`.

- [ ] **Step 4: Run tests**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.RoutedWalksTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/otaroid/arrivals/widget app/src/test/java/otaroid/arrivals/widget/RoutedWalksTest.kt
git commit -m "feat(walk): route walks to nearby favorites over OSM streets"
```

---

### Task 5: Timed > routed > estimate

**Files:**
- Modify: `app/src/main/java/otaroid/arrivals/widget/domain/usecase/ResolveWalkUseCase.kt`
- Modify: `app/src/main/java/otaroid/arrivals/widget/session/LeaveSession.kt:68`
- Modify: `app/src/main/java/otaroid/arrivals/widget/ui/preview/PreviewSamples.kt:194`
- Test: `app/src/test/java/otaroid/arrivals/widget/RoutedWalksTest.kt` (add cases)

**Interfaces:**
- Consumes: `PlacesRepository.routedWalks` (Task 3).
- Produces: `enum class WalkSource { TIMED, ROUTED, EST }`; `Walk(seconds: Int, place: Place?, source: WalkSource)`, replacing `isLearned: Boolean`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun `timed walk beats routed`()       // timings [200, 220, 240] and RoutedWalk(500) → Walk(220, P, TIMED)
@Test fun `routed walk beats estimate`()    // no timings, RoutedWalk(500) → Walk(500, P, ROUTED)
@Test fun `estimate when neither`()         // → source EST, seconds == estimatedWalkSeconds(P, stop)
@Test fun `away from places is estimate`()  // fix not at any place → source EST, place null
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.RoutedWalksTest"`
Expected: FAIL, unresolved `WalkSource`.

- [ ] **Step 3: Implement**

In `ResolveWalkUseCase`, use timings when they are non-empty (`walkSeconds(timings, …)`, `TIMED`). Otherwise use the stored `RoutedWalk.seconds` (`ROUTED`). Otherwise use `estimatedWalkSeconds` (`EST`). `LeaveSession` label: `"WALK ${(it.seconds + 30) / 60} MIN ${it.source.name}"`. `PreviewSamples`: `source = WalkSource.TIMED`.

- [ ] **Step 4: Run all unit tests**

Run: `./gradlew testDebugUnitTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/otaroid/arrivals/widget app/src/test
git commit -m "feat(walk): prefer timed, then OSM-routed, then estimated walk"
```

---

### Task 6: Nominatim fallback in Ask

**Files:**
- Create: `app/src/main/java/otaroid/arrivals/widget/domain/repository/GeocoderRepository.kt`
- Create: `app/src/main/java/otaroid/arrivals/widget/data/repository/NominatimGeocoderRepository.kt`
- Modify: `app/src/main/java/otaroid/arrivals/widget/domain/usecase/AskTripUseCase.kt:70-76`
- Modify: `app/src/main/java/otaroid/arrivals/widget/di/AppContainer.kt:143-144`
- Test: `app/src/test/java/otaroid/arrivals/widget/AskGeocodeTest.kt`

**Interfaces:**
- Consumes: `OsmApi.search`, `NominatimPlaceDto.coordinates()` (Task 2); `AppContainer.osmApi` (Task 4).
- Produces: `data class GeocodedPlace(val name: String, val coordinates: Coordinates)`; `interface GeocoderRepository { suspend fun search(query: String): Result<GeocodedPlace?> }` (success-null means no match). `AskTripUseCase` gets the constructor parameter `geocoder: GeocoderRepository`, after `stopsRepository`.

- [ ] **Step 1: Write the failing tests** (fake assistant returns `"Rustaveli Theatre\nTIME: NOW\nMODE: DEPART"`, with no matching place or stop)

```kotlin
@Test fun `nominatim hit plans to it`()          // geocoder → GeocodedPlace("Rustaveli Theatre", c) → Planned(destination = "Rustaveli Theatre"), planner called with to == c
@Test fun `nominatim miss is unknown place`()    // geocoder → success(null) → UnknownPlace("Rustaveli Theatre")
@Test fun `nominatim failure is offline`()       // geocoder → failure → Offline
@Test fun `stop match never calls nominatim`()   // destination matches a stop name → geocoder call count 0
```

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew testDebugUnitTest --tests "otaroid.arrivals.widget.AskGeocodeTest"`
Expected: FAIL.

- [ ] **Step 3: Implement**

`NominatimGeocoderRepository` takes the first result with parseable coordinates. The name is `name` when it isn't blank, else the first comma-separated part of `displayName`. In `AskTripUseCase`, after `bestMatch` misses, call `geocoder.search(query.destination)`: failure returns `AskedTrip.Offline`, null returns `UnknownPlace`.

- [ ] **Step 4: Run all unit tests, then lint**

Run: `./gradlew testDebugUnitTest lint`
Expected: PASS, no new lint issues.

- [ ] **Step 5: Device check**

`./gradlew :app:installDebug`. On a Nano-capable phone, ask `✦ WHERE TO?` for an address that isn't a stop, e.g. "rustaveli theatre".
Expected: itineraries to that point. If Nano is unavailable, record that the check was skipped.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/otaroid/arrivals/widget app/src/test/java/otaroid/arrivals/widget/AskGeocodeTest.kt
git commit -m "feat(ask): fall back to Nominatim for destinations that are not stops"
```

---

### Task 7: Docs

**Files:**
- Modify: `CLAUDE.md` (**Leave times** paragraph, **Gemini Nano → Ask** bullet)

- [ ] **Step 1: Document the walk priority, the Nominatim fallback and the `OsmApi` seam**

- **Leave times:** walk = timed median, else OSM-routed (`RefreshRoutedWalksUseCase`, run from `keepTripsArmed`, never from the worker), else straight line × 1.3.
- **Ask:** places, then stops, then Nominatim (bounded to Tbilisi, submit-only).
- One line on `OsmApi`: its own client, User-Agent, no TTC key.

- [ ] **Step 2: Commit**

```bash
git add CLAUDE.md
git commit -m "docs: OSM routing and geocoding"
```
