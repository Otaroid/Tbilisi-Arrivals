package otaroid.arrivals.widget.domain.model

data class Arrival(
    val routeName: String,
    val headsign: String,
    val isRealtime: Boolean,
    /** Minutes until arrival, or null when neither a realtime nor a scheduled time is known. */
    val waitMinutes: Int?,
)

/** Unknown wait times sink to the bottom of a board. */
val SoonestFirst: Comparator<Arrival> = compareBy { it.waitMinutes ?: Int.MAX_VALUE }

/**
 * Arrivals for one stop. [Unavailable] (the fetch failed) stays distinct from a
 * [Ready] empty list (the stop simply has nothing upcoming) — both surfaces render
 * them differently.
 */
sealed interface ArrivalsState {
    data object Loading : ArrivalsState

    data object Unavailable : ArrivalsState

    data class Ready(val arrivals: List<Arrival>) : ArrivalsState
}
