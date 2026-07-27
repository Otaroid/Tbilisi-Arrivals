package otaroid.arrivals.widget.ui.settings

import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval

/** Everything the settings screen can ask the ViewModel to do. */
sealed interface SettingsAction {
    data class SelectRefreshInterval(val interval: RefreshInterval) : SettingsAction

    data class SelectBoardTheme(val theme: BoardTheme) : SettingsAction
}
