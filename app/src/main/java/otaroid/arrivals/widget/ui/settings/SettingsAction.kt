package otaroid.arrivals.widget.ui.settings

import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay

/** Everything the settings screen can ask the ViewModel to do. */
sealed interface SettingsAction {
    data class SelectRefreshInterval(val interval: RefreshInterval) : SettingsAction

    data class SelectBoardTheme(val theme: BoardTheme) : SettingsAction

    data class SelectUpdatedAtDisplay(val display: UpdatedAtDisplay) : SettingsAction

    data object StartAddPlace : SettingsAction

    data class EditPlaceName(val text: String) : SettingsAction

    data object ConfirmAddPlace : SettingsAction

    data object DismissAddPlace : SettingsAction

    data class RemovePlace(val placeId: String) : SettingsAction

    data object StartAddTrip : SettingsAction

    data class EditTrip(val draft: TripDraft) : SettingsAction

    data object ConfirmTrip : SettingsAction

    data object DismissTrip : SettingsAction

    data class RemoveTrip(val tripId: String) : SettingsAction

    data class CheckTrip(val tripId: String) : SettingsAction
}
