package otaroid.arrivals.widget.ui.main

import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.Stop

/** Everything the main screen can ask the ViewModel to do. */
sealed interface MainAction {
    data class SelectTab(val tab: BoardTab) : MainAction

    /** Reloads whichever tab is showing. */
    data object Refresh : MainAction

    /**
     * Sent every few seconds while the board is on screen: reloads the showing tab's arrivals,
     * quietly, once they are a minute old.
     */
    data object RefreshIfStale : MainAction

    /** The location permission prompt closed — reload nearby with whatever we now have. */
    data object LocationPermissionResolved : MainAction

    /** Unstars a starred stop; for an unstarred one, opens the route picker first. */
    data class ToggleFavorite(val stop: Stop) : MainAction

    data class RemoveFavorite(val stop: FavoriteStop) : MainAction

    /** Opens the "call this stop…" prompt for a starred stop. */
    data class RenameFavorite(val stop: FavoriteStop) : MainAction

    /** Types into the open rename prompt. */
    data class EditFavoriteName(val text: String) : MainAction

    /** Applies the typed label; an empty one restores the official stop name. */
    data object ConfirmRename : MainAction

    data object DismissRename : MainAction

    /** Keeps or drops one route in the open route picker. */
    data class ToggleRoute(val routeName: String) : MainAction

    data class SetAllRoutes(val keep: Boolean) : MainAction

    /** Stars the picked stop, showing only the routes still selected. */
    data object ConfirmFavorite : MainAction

    data object DismissRoutePicker : MainAction

    /** A route's row was tapped: open the live tracker. Navigation, so the route handles it. */
    data class TrackRoute(val stopId: String, val stopName: String, val routeName: String) : MainAction
}
