package otaroid.arrivals.widget.ui.settings

import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.RouteAccuracy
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
    val trips: List<TripUi> = emptyList(),
    /** Non-null while the trip editor is open. */
    val tripDraft: TripDraft? = null,
    /** What has been measured of each route at each stop, best-known first. */
    val accuracy: List<RouteAccuracy> = emptyList(),
)

/** `HOME → WORK` over `MON TUE WED THU FRI · 08:00–08:45`. */
data class TripUi(val id: String, val route: String, val schedule: String)

/** The trip editor's fields, kept as typed until SAVE checks them. */
data class TripDraft(
    val fromIndex: Int = 0,
    val toIndex: Int = 1,
    val days: Set<java.time.DayOfWeek> = java.time.DayOfWeek.entries.take(5).toSet(),
    val start: String = "08:00",
    val end: String = "08:45",
    val error: String? = null,
)

/** A saved place and how many walks from it have been timed so far. */
data class PlaceUi(
    val id: String,
    val name: String,
    val walksTimed: Int,
)
