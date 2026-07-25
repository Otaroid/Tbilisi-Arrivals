package otaroid.arrivals.widget.ui.main

import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.usecase.NearbyStops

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

data class MainUiState(
    val tab: BoardTab = BoardTab.NEARBY,
    val nearby: List<NearbyStopUi> = emptyList(),
    val isLoadingNearby: Boolean = false,
    val usingFallbackLocation: Boolean = false,
    val favorites: List<FavoriteStopUi> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
)

/** Rebuilds the favorites list, carrying over arrivals already on screen. */
internal fun MainUiState.withFavorites(updated: List<FavoriteStop>): MainUiState {
    val known = favorites.associate { it.stop.id to it.arrivals }
    return copy(
        favorites = updated.map { FavoriteStopUi(it, known[it.id] ?: ArrivalsState.Loading) },
        favoriteIds = updated.mapTo(LinkedHashSet()) { it.id },
    )
}

internal fun MainUiState.withNearby(nearby: NearbyStops): MainUiState = copy(
    nearby = nearby.stops.map { NearbyStopUi(it.stop, it.distanceMeters) },
    usingFallbackLocation = nearby.usingFallbackOrigin,
    isLoadingNearby = false,
    errorMessage = null,
)

internal fun MainUiState.withError(message: String): MainUiState =
    copy(isLoadingNearby = false, errorMessage = message)

/** A stop can appear in both tabs, so both lists take the update. */
internal fun MainUiState.withArrivals(stopId: String, arrivals: ArrivalsState): MainUiState = copy(
    nearby = nearby.map { if (it.stop.id == stopId) it.copy(arrivals = arrivals) else it },
    favorites = favorites.map { if (it.stop.id == stopId) it.copy(arrivals = arrivals) else it },
)
