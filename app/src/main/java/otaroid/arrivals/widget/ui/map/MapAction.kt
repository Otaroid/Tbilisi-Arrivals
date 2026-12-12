package otaroid.arrivals.widget.ui.map

import otaroid.arrivals.widget.domain.model.MapBounds
import otaroid.arrivals.widget.domain.model.Stop

/** Everything the map screen can ask the ViewModel to do. */
sealed interface MapAction {
    /**
     * The map settled somewhere new. Not a reload — the whole stop list is already in hand,
     * so this only re-picks which stops are pins.
     */
    data class ViewportChanged(val bounds: MapBounds) : MapAction

    data class SelectStop(val stop: Stop) : MapAction

    data object DismissSelection : MapAction

    /** Stars or unstars the stop the popup is showing. */
    data object ToggleSelectedFavorite : MapAction

    /** The stop list failed to load and the rider asked again. */
    data object Retry : MapAction

    /** A route's row in the popup was tapped: open the live tracker. Handled by the route. */
    data class TrackRoute(val stopId: String, val stopName: String, val routeName: String) : MapAction
}
