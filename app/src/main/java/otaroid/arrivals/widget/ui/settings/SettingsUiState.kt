package otaroid.arrivals.widget.ui.settings

import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay

/**
 * The stored settings as the screen shows them. Defaults match the stored ones, so the
 * first frame — drawn before DataStore answers — already reads correctly for a new install.
 */
data class SettingsUiState(
    val refreshInterval: RefreshInterval = RefreshInterval.Default,
    val boardTheme: BoardTheme = BoardTheme.Default,
    val updatedAtDisplay: UpdatedAtDisplay = UpdatedAtDisplay.Default,
)
