package otaroid.arrivals.widget.ui.main

import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.RouteOption
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.domain.usecase.NearbyStops
import otaroid.arrivals.widget.domain.usecase.StopArrivals

enum class BoardTab { NEARBY, FAVORITES }

data class NearbyStopUi(
    val stop: Stop,
    val distanceMeters: Double,
    val arrivals: ArrivalsState = ArrivalsState.Loading,
)

data class FavoriteStopUi(
    val stop: FavoriteStop,
    val arrivals: ArrivalsState = ArrivalsState.Loading,
)

/**
 * The open "which buses?" prompt. Every route starts selected — starring is about
 * filtering unwanted buses out, not opting each one in.
 */
data class RoutePickerUi(
    val stop: Stop,
    val routes: List<RouteOption> = emptyList(),
    val selected: Set<String> = emptySet(),
    val isLoadingRoutes: Boolean = true,
) {
    /** No route list came back, so the stop can only be starred unfiltered. */
    val hasChoice: Boolean get() = routes.isNotEmpty()

    val canApply: Boolean get() = !isLoadingRoutes && (selected.isNotEmpty() || !hasChoice)

    /**
     * Keeping every route is stored as no filter at all, so routes added to the stop
     * later still show up.
     */
    fun appliedFilter(): Set<String> = if (selected.size == routes.size) emptySet() else selected
}

/**
 * The open "call this stop…" prompt. [officialName] is what an emptied field falls back
 * to, so clearing the label is a visible choice rather than a blank card.
 */
data class RenameStopUi(
    val stopId: String,
    val officialName: String,
    val text: String = "",
) {
    /** Applying an empty field drops the rider's label instead of setting one. */
    val isClearing: Boolean get() = text.isBlank()

    val preview: String get() = text.trim().takeIf { it.isNotEmpty() } ?: officialName
}

/**
 * Per-board refresh bookkeeping: drives that board's pull indicator and the header clock.
 * Tracked per tab because the two boards reload independently.
 */
data class BoardStatus(
    val isRefreshing: Boolean = false,
    val updatedAt: Long? = null,
)

data class MainUiState(
    val tab: BoardTab = BoardTab.NEARBY,
    val nearby: List<NearbyStopUi> = emptyList(),
    val nearbyStatus: BoardStatus = BoardStatus(),
    val usingFallbackLocation: Boolean = false,
    val favorites: List<FavoriteStopUi> = emptyList(),
    val favoritesStatus: BoardStatus = BoardStatus(),
    val favoriteIds: Set<String> = emptySet(),
    val routePicker: RoutePickerUi? = null,
    val rename: RenameStopUi? = null,
    val errorMessage: String? = null,
    /** One setting for the whole board, not per-tab bookkeeping — hence not on [BoardStatus]. */
    val updatedAtDisplay: UpdatedAtDisplay = UpdatedAtDisplay.Default,
    /** Gemini Nano's line over the favorites board; null without Nano or without a usable reply. */
    val favoritesSummary: String? = null,
    /** Nano runs on this phone, so the `✦ WHERE TO?` row is worth showing. */
    val canAsk: Boolean = false,
) {
    /** The header reports on whichever board is showing. */
    val status: BoardStatus get() = when (tab) {
        BoardTab.NEARBY -> nearbyStatus
        BoardTab.FAVORITES -> favoritesStatus
    }

    /**
     * Nothing on the nearby board, nothing on its way and nothing that already failed: the
     * location prompt still has to run. False once the board has an answer of any kind, so
     * re-entering the screen costs no reload and a failed load waits for a pull instead.
     */
    val needsInitialNearbyLoad: Boolean
        get() = nearby.isEmpty() && !nearbyStatus.isRefreshing && errorMessage == null
}

internal fun MainUiState.refreshing(tab: BoardTab): MainUiState =
    withStatus(tab) { it.copy(isRefreshing = true) }

/** A board is only "as of" a time once every stop on it has come back. */
internal fun MainUiState.settled(tab: BoardTab, at: Long): MainUiState =
    withStatus(tab) { BoardStatus(isRefreshing = false, updatedAt = at) }

private fun MainUiState.withStatus(
    tab: BoardTab,
    update: (BoardStatus) -> BoardStatus,
): MainUiState = when (tab) {
    BoardTab.NEARBY -> copy(nearbyStatus = update(nearbyStatus))
    BoardTab.FAVORITES -> copy(favoritesStatus = update(favoritesStatus))
}

/** Rebuilds the favorites list, carrying over arrivals already on screen. */
internal fun MainUiState.withFavorites(updated: List<FavoriteStop>): MainUiState {
    val known = favorites.associate { it.stop.id to it.arrivals }
    return copy(
        favorites = updated.map { FavoriteStopUi(it, known[it.id] ?: ArrivalsState.Loading) },
        favoriteIds = updated.mapTo(LinkedHashSet()) { it.id },
    )
}

/** The stop list landing is only half the reload — arrivals are still on their way in. */
internal fun MainUiState.withNearby(nearby: NearbyStops): MainUiState = copy(
    nearby = nearby.stops.map { NearbyStopUi(it.stop, it.distanceMeters) },
    usingFallbackLocation = nearby.usingFallbackOrigin,
    errorMessage = null,
)

internal fun MainUiState.withError(message: String): MainUiState = copy(
    nearbyStatus = nearbyStatus.copy(isRefreshing = false),
    errorMessage = message,
)

/**
 * The two boards take their arrivals separately: a favorite shows only its picked routes,
 * while the same stop in the nearby list still shows every bus.
 */
internal fun MainUiState.withNearbyArrivals(loaded: StopArrivals): MainUiState = copy(
    nearby = nearby.map {
        if (it.stop.id == loaded.stopId) it.copy(arrivals = loaded.arrivals) else it
    },
)

internal fun MainUiState.withFavoriteArrivals(loaded: StopArrivals): MainUiState = copy(
    favorites = favorites.map {
        if (it.stop.id == loaded.stopId) it.copy(arrivals = loaded.arrivals) else it
    },
)

internal fun MainUiState.pickingRoutesFor(stop: Stop): MainUiState =
    copy(routePicker = RoutePickerUi(stop))

/** Ignored when the prompt has since been dismissed or moved to another stop. */
internal fun MainUiState.withPickerRoutes(
    stopId: String,
    routes: List<RouteOption>,
): MainUiState {
    val picker = routePicker?.takeIf { it.stop.id == stopId } ?: return this
    return copy(
        routePicker = picker.copy(
            routes = routes,
            selected = routes.routeNames(),
            isLoadingRoutes = false,
        ),
    )
}

internal fun MainUiState.withRouteToggled(routeName: String): MainUiState = copy(
    routePicker = routePicker?.let {
        val selected = if (routeName in it.selected) {
            it.selected - routeName
        } else {
            it.selected + routeName
        }
        it.copy(selected = selected)
    },
)

internal fun MainUiState.withAllRoutes(keep: Boolean): MainUiState = copy(
    routePicker = routePicker?.let {
        it.copy(selected = if (keep) it.routes.routeNames() else emptySet())
    },
)

internal fun MainUiState.withoutRoutePicker(): MainUiState = copy(routePicker = null)

/** The field opens on the label already in use, so a tweak beats a retype. */
internal fun MainUiState.renaming(stop: FavoriteStop): MainUiState = copy(
    rename = RenameStopUi(
        stopId = stop.id,
        officialName = stop.name,
        text = stop.customName.orEmpty(),
    ),
)

internal fun MainUiState.withRenameText(text: String): MainUiState =
    copy(rename = rename?.copy(text = text))

internal fun MainUiState.withoutRename(): MainUiState = copy(rename = null)

private fun List<RouteOption>.routeNames(): Set<String> =
    mapTo(LinkedHashSet()) { it.routeName }
