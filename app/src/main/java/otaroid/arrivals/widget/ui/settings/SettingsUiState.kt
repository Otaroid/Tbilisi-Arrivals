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
    val places: List<PlaceUi> = emptyList(),
    /** Non-null while the `SAVE HERE` name prompt is open. */
    val newPlaceName: String? = null,
    /** Why the last `SAVE HERE` did not save, if it did not. */
    val placeError: String? = null,
)

/** A saved place and how many walks from it have been timed so far. */
data class PlaceUi(
    val id: String,
    val name: String,
    val walksTimed: Int,
)
