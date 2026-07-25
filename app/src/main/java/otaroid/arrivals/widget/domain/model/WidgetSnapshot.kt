package otaroid.arrivals.widget.domain.model

/** One stop's rendered board inside a [WidgetSnapshot]. */
data class StopBoard(
    val stopId: String,
    val code: String?,
    val name: String,
    val arrivals: ArrivalsState,
    /** Meters from the current location; set only for the nearest-favorite board. */
    val distanceMeters: Double? = null,
)

/**
 * Everything the widget draws, captured at [updatedAt]. The widget never fetches:
 * a worker publishes snapshots, the widget only renders the latest one.
 */
data class WidgetSnapshot(
    val updatedAt: Long,
    val boards: List<StopBoard>,
)
