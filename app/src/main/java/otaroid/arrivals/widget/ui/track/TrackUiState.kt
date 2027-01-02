package otaroid.arrivals.widget.ui.track

import otaroid.arrivals.widget.domain.model.RouteAccuracy
import otaroid.arrivals.widget.domain.usecase.TrackResult

/**
 * [result] is null until the first poll answers. [isStale] is set when a poll failed while buses
 * were showing: they stay on screen, marked, rather than blanking to a state that is not true.
 */
data class TrackUiState(
    val stopId: String,
    val stopName: String,
    val routeName: String,
    val result: TrackResult? = null,
    val isStale: Boolean = false,
    /** How this route's times have held up at this stop; null before any bus was measured. */
    val accuracy: RouteAccuracy? = null,
)
