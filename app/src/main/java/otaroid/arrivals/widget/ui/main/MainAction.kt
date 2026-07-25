package otaroid.arrivals.widget.ui.main

import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.Stop

/** Everything the main screen can ask the ViewModel to do. */
sealed interface MainAction {
    data class SelectTab(val tab: BoardTab) : MainAction

    /** Reloads whichever tab is showing. */
    data object Refresh : MainAction

    /** The location permission prompt closed — reload nearby with whatever we now have. */
    data object LocationPermissionResolved : MainAction

    data class ToggleFavorite(val stop: Stop) : MainAction

    data class RemoveFavorite(val stop: FavoriteStop) : MainAction
}
