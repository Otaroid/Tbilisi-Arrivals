package otaroid.arrivals.widget.ui.preview

import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.RouteOption
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.StopBoard
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.domain.model.routeOptions
import otaroid.arrivals.widget.ui.main.BoardStatus
import otaroid.arrivals.widget.ui.main.BoardTab
import otaroid.arrivals.widget.ui.main.FavoriteStopUi
import otaroid.arrivals.widget.ui.main.MainUiState
import otaroid.arrivals.widget.ui.main.NearbyStopUi
import otaroid.arrivals.widget.ui.map.MapPin
import otaroid.arrivals.widget.ui.map.MapSelectionUi
import otaroid.arrivals.widget.ui.map.MapUiState
import otaroid.arrivals.widget.ui.main.RenameStopUi
import otaroid.arrivals.widget.ui.main.RoutePickerUi

/**
 * Board data for `@Preview`: real Tbilisi stops and routes, so a preview reads the way the
 * app does, and fixed, so it renders the same every time — a preview that moved on its own
 * would be no use for spotting when the board moved.
 *
 * Between them the samples take every branch a board has: a stop with no code, an arrival
 * with no known time, a stop whose fetch failed, one still loading, and an empty list.
 */

/** The one "as of" time behind every `UPD HH:MM` in a preview. */
internal const val SampleUpdatedAt = 1_772_000_000_000L

internal val SampleArrivals = listOf(
    Arrival(routeName = "37", headsign = "Vazisubani", isRealtime = true, waitMinutes = 0),
    Arrival(routeName = "306", headsign = "Airport", isRealtime = true, waitMinutes = 4),
    Arrival(routeName = "4", headsign = "Didi Dighomi", isRealtime = false, waitMinutes = 12),
    // Neither realtime nor scheduled: the countdown cell reads `--`.
    Arrival(routeName = "55", headsign = "Vake Park", isRealtime = false, waitMinutes = null),
)

internal val SampleStop = Stop(
    id = "1:2201",
    code = "2201",
    name = "Rustaveli Metro",
    coordinates = Coordinates(latitude = 41.6977, longitude = 44.7996),
)

private val LibertySquare = Stop(
    id = "1:0104",
    code = "104",
    name = "Liberty Square",
    coordinates = Coordinates(latitude = 41.6934, longitude = 44.8015),
)

/** No stop code: the meta line drops the `STOP #…` half rather than printing a blank one. */
private val VakePark = Stop(
    id = "1:1173",
    code = null,
    name = "Vake Park",
    coordinates = Coordinates(latitude = 41.7093, longitude = 44.7527),
)

private val StationSquare = Stop(
    id = "1:0912",
    code = "912",
    name = "Station Square",
    coordinates = Coordinates(latitude = 41.7182, longitude = 44.7913),
)

internal val SampleNearbyStops = listOf(
    NearbyStopUi(SampleStop, distanceMeters = 84.0, ArrivalsState.Ready(SampleArrivals)),
    NearbyStopUi(LibertySquare, distanceMeters = 320.0, ArrivalsState.Ready(SampleArrivals.take(2))),
    NearbyStopUi(VakePark, distanceMeters = 1240.0, ArrivalsState.Unavailable),
    NearbyStopUi(StationSquare, distanceMeters = 1810.0, ArrivalsState.Loading),
)

internal val SampleFavorites = listOf(
    // Renamed and filtered down to two routes — a favorite the rider has set up properly.
    FavoriteStopUi(
        FavoriteStop(
            id = SampleStop.id,
            code = SampleStop.code,
            name = SampleStop.name,
            routeFilter = setOf("37", "306"),
            customName = "Work",
        ),
        ArrivalsState.Ready(SampleArrivals.take(2)),
    ),
    // Starred as it came, and nothing due: `ALL BUSES` over `NO ARRIVALS`.
    FavoriteStopUi(
        FavoriteStop(
            id = LibertySquare.id,
            code = LibertySquare.code,
            name = LibertySquare.name,
        ),
        ArrivalsState.Ready(emptyList()),
    ),
)

/**
 * One screenful of map. Starred stops are lit and the rest dim, so a preview shows both pin
 * colours — the map itself renders no tiles outside a device.
 */
internal val SampleMapPins = listOf(
    MapPin(SampleStop, isFavorite = true),
    MapPin(LibertySquare, isFavorite = true),
    MapPin(VakePark, isFavorite = false),
    MapPin(StationSquare, isFavorite = false),
)

internal val SampleMapState = MapUiState(
    origin = SampleStop.coordinates,
    isLoading = false,
    pins = SampleMapPins,
)

/** A tapped pin with its board already in: what the popup looks like a moment after it opens. */
internal val SampleMapSelection = MapSelectionUi(
    stop = SampleStop,
    isFavorite = true,
    distanceMeters = 84.0,
    arrivals = ArrivalsState.Ready(SampleArrivals.take(3)),
)

internal val SampleRouteOptions: List<RouteOption> = SampleArrivals.routeOptions()

/** One route unchecked, so the header reads `SHOW BUSES (3/4)` rather than all-or-nothing. */
internal val SampleRoutePicker = RoutePickerUi(
    stop = SampleStop,
    routes = SampleRouteOptions,
    selected = setOf("4", "37", "306"),
    isLoadingRoutes = false,
)

internal val SampleRename = RenameStopUi(
    stopId = SampleStop.id,
    officialName = SampleStop.name,
    text = "Work",
)

internal val SampleNearbyBoardState = MainUiState(
    tab = BoardTab.NEARBY,
    nearby = SampleNearbyStops,
    nearbyStatus = BoardStatus(updatedAt = SampleUpdatedAt),
    favorites = SampleFavorites,
    favoriteIds = SampleFavorites.mapTo(LinkedHashSet()) { it.stop.id },
)

internal val SampleFavoritesBoardState = SampleNearbyBoardState.copy(
    tab = BoardTab.FAVORITES,
    favoritesStatus = BoardStatus(updatedAt = SampleUpdatedAt),
)

/**
 * What the widget holds: the three nearest favorites, nearest first, each with its distance.
 * It draws one of them at a time — which one is the rider's toggle, not part of the snapshot.
 */
internal val SampleWidgetSnapshot = WidgetSnapshot(
    updatedAt = SampleUpdatedAt,
    boards = listOf(
        StopBoard(
            stopId = SampleStop.id,
            code = SampleStop.code,
            name = "Work",
            arrivals = ArrivalsState.Ready(SampleArrivals.take(3)),
            distanceMeters = 84.0,
        ),
        StopBoard(
            stopId = LibertySquare.id,
            code = LibertySquare.code,
            name = LibertySquare.name,
            arrivals = ArrivalsState.Ready(emptyList()),
            distanceMeters = 320.0,
        ),
        StopBoard(
            stopId = VakePark.id,
            code = VakePark.code,
            name = VakePark.name,
            arrivals = ArrivalsState.Unavailable,
            distanceMeters = 1240.0,
        ),
    ),
)

/** A `GO` from home, before the rider has left: a timed walk, a target bus and its fallback. */
internal val SampleLeaveSession = otaroid.arrivals.widget.session.LeaveSession(
    stopId = SampleStop.id,
    stopName = SampleStop.name,
    walk = otaroid.arrivals.widget.domain.usecase.Walk(
        seconds = 180,
        place = otaroid.arrivals.widget.domain.model.Place("home", "HOME", SampleStop.coordinates),
        source = otaroid.arrivals.widget.domain.usecase.WalkSource.TIMED,
    ),
    arrivals = ArrivalsState.Ready(SampleArrivals),
    fetchedAtMillis = SampleUpdatedAt,
    startedAtMillis = SampleUpdatedAt,
)

/** Gemini Nano's line over the favorites board. */
internal const val SampleBoardSummary = "306 FROM FREEDOM SQUARE IN 4 MIN IS YOUR BEST BET"

/** A typed request read and planned: two ways to Vake Park, arriving by 09:00. */
internal val SampleAskState = otaroid.arrivals.widget.ui.ask.AskUiState(
    query = "vake park by 9",
    result = otaroid.arrivals.widget.domain.usecase.AskedTrip.Planned(
        destination = VakePark.name,
        query = otaroid.arrivals.widget.domain.usecase.TripQuery(
            destination = "Vake Park",
            atMillis = SampleUpdatedAt + 40 * 60_000L,
            arriveBy = true,
        ),
        itineraries = listOf(0L, 6L).map { offset ->
            val start = SampleUpdatedAt + offset * 60_000L
            otaroid.arrivals.widget.domain.model.Itinerary(
                startMillis = start,
                endMillis = start + 31 * 60_000L,
                legs = listOf(
                    sampleLeg("WALK", null, "Home", start, 4),
                    sampleLeg("BUS", "306", SampleStop.name, start + 4 * 60_000L, 22),
                    sampleLeg("WALK", null, VakePark.name, start + 26 * 60_000L, 5),
                ),
            )
        },
    ),
)

private fun sampleLeg(mode: String, route: String?, from: String, start: Long, minutes: Int) =
    otaroid.arrivals.widget.domain.model.Leg(
        mode = mode,
        routeName = route,
        fromName = from,
        from = SampleStop.coordinates,
        startMillis = start,
        endMillis = start + minutes * 60_000L,
        isRealtime = route != null,
    )

/** Route 301 through [SampleStop]: its stops at 250 m steps east, the road straight between them. */
internal val SampleTrackedRoute: otaroid.arrivals.widget.domain.model.TrackedRoute = run {
    val stops = (0..4).map { i ->
        if (i == 4) SampleStop else SampleStop.copy(
            id = "track-$i",
            code = "${900 + i}",
            name = "STOP $i",
            coordinates = SampleStop.coordinates.copy(longitude = SampleStop.coordinates.longitude - (4 - i) * 0.003),
        )
    }
    otaroid.arrivals.widget.domain.model.TrackedRoute(
        routeId = "1:R301",
        shortName = "301",
        patterns = listOf(otaroid.arrivals.widget.domain.model.RoutePattern("0:01", stops, stops.map { it.coordinates })),
    )
}

/** The next three, nearest first; the second is further off than its minutes say, the third has none. */
internal val SampleApproachingBuses = listOf(
    otaroid.arrivals.widget.domain.model.ApproachingBus("1:3864", SampleStop.coordinates, 1, 180, 1),
    otaroid.arrivals.widget.domain.model.ApproachingBus("1:3871", SampleStop.coordinates, 4, 1_240, 3, positionMinutes = 10),
    otaroid.arrivals.widget.domain.model.ApproachingBus("1:3902", SampleStop.coordinates, 9, 3_050, null),
)

/** A route with a score, and one still learning. */
internal val SampleAccuracy = listOf(
    otaroid.arrivals.widget.domain.model.RouteAccuracy(
        stopId = SampleStop.id, stopName = SampleStop.name, routeName = "301",
        readings = 320, onTime = 237, arrivals = 29, ghosts = 2,
        usualLateSeconds = 115, marginSeconds = 75, positionMarginSeconds = 60, metersPerMinute = 260,
    ),
    otaroid.arrivals.widget.domain.model.RouteAccuracy(
        stopId = LibertySquare.id, stopName = LibertySquare.name, routeName = "306",
        readings = 41, onTime = 30, arrivals = 4, ghosts = 0,
        usualLateSeconds = 50, marginSeconds = null, positionMarginSeconds = null, metersPerMinute = 240,
    ),
)

internal val SampleTrackState = otaroid.arrivals.widget.ui.track.TrackUiState(
    stopId = SampleStop.id,
    stopName = SampleStop.name,
    routeName = "301",
    result = otaroid.arrivals.widget.domain.usecase.TrackResult.Buses(SampleTrackedRoute, SampleApproachingBuses),
    accuracy = SampleAccuracy.first(),
)
