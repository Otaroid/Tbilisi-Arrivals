package otaroid.arrivals.widget.ui.map

import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Stop

/** One dot on the map. A starred stop is drawn lit, everything else dim. */
data class MapPin(
    val stop: Stop,
    val isFavorite: Boolean,
)

/**
 * The tapped stop, as the popup over the map reads it: a board of its own, so it carries the
 * stop's arrivals the way a card on the favorites list does. The distance is from where the
 * map opened, not from the middle of the current view — it answers "how far is that from me?".
 */
data class MapSelectionUi(
    val stop: Stop,
    val isFavorite: Boolean,
    val distanceMeters: Double,
    /** Fetched when the pin is tapped, so a popup always opens on [ArrivalsState.Loading]. */
    val arrivals: ArrivalsState = ArrivalsState.Loading,
)

data class MapUiState(
    /** Where the map opens, and what a selected pin's distance is measured from. */
    val origin: Coordinates = Coordinates.TBILISI_CENTER,
    val usingFallbackOrigin: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    /** The screenful the map is drawing — see [otaroid.arrivals.widget.domain.inside]. */
    val pins: List<MapPin> = emptyList(),
    /** Stops in view the pin cap left off, so the map can own up to them. */
    val hiddenPinCount: Int = 0,
    val selection: MapSelectionUi? = null,
) {
    /**
     * True once there is a camera to open on. The map is not attached before this, so it
     * cannot open on the city center and jump to the rider a moment later.
     */
    val hasCamera: Boolean get() = !isLoading && errorMessage == null
}
