package otaroid.arrivals.widget.domain.model

/** One stop's rendered board inside a [WidgetSnapshot]. */
data class StopBoard(
    val stopId: String,
    val code: String?,
    val name: String,
    val arrivals: ArrivalsState,
    /** Meters from the current location; set only when the boards were ranked by distance. */
    val distanceMeters: Double? = null,
    /** When to leave the saved place the rider is at for this stop; null when not at one. */
    val leave: LeaveAt? = null,
)

/** `LEAVE 08:12 · 12` — a wall-clock time, since the widget is redrawn far too rarely to count down. */
data class LeaveAt(
    val atMillis: Long,
    val routeName: String,
    val isRealtime: Boolean,
)

/**
 * Everything the widget draws, captured at [updatedAt]. The widget never fetches:
 * a worker publishes snapshots, the widget only renders the latest one.
 *
 * [boards] holds every stop the widget can show; it draws one of them at a time and the
 * rider's toggle moves between them — see [selectedIndex].
 */
data class WidgetSnapshot(
    val updatedAt: Long,
    val boards: List<StopBoard>,
)

/**
 * Which board the widget draws. The pick is a stop id rather than a position, so it survives
 * a refresh that reorders the boards; one that has dropped off the snapshot — unstarred, or
 * walked out of the nearest few — reads as the first board.
 */
fun List<StopBoard>.selectedIndex(selectedStopId: String?): Int =
    indexOfFirst { it.stopId == selectedStopId }.takeIf { it >= 0 } ?: 0

/** The stop one toggle on from [selectedStopId], wrapping; null when there is only one board. */
fun List<StopBoard>.stopAfter(selectedStopId: String?): String? =
    if (size <= 1) null else this[(selectedIndex(selectedStopId) + 1) % size].stopId
