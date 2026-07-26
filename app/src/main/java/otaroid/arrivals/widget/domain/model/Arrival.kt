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

/** Route names ordered the way a rider reads them: 3 before 37 before 306, digits first. */
val ByRouteName: Comparator<String> = compareBy({ it.toIntOrNull() ?: Int.MAX_VALUE }, { it })

/**
 * Keeps only the routes in [routeNames]. An empty filter means "every route at the stop",
 * so a favorite left unfiltered also picks up routes added to the network later.
 */
fun List<Arrival>.forRoutes(routeNames: Set<String>): List<Arrival> =
    if (routeNames.isEmpty()) this else filter { it.routeName in routeNames }

/**
 * One route calling at a stop and where it was seen heading. A route usually has one
 * [destinations] entry, but a stop served in both directions reports several.
 */
data class RouteOption(
    val routeName: String,
    val destinations: List<String>,
)

/** The distinct routes calling at a stop, in rider order, each with its destinations. */
fun List<Arrival>.routeOptions(): List<RouteOption> =
    groupBy { it.routeName }
        .map { (routeName, arrivals) ->
            RouteOption(
                routeName = routeName,
                destinations = arrivals.map { it.headsign }.filter { it.isNotBlank() }.distinct(),
            )
        }
        .sortedWith(compareBy(ByRouteName) { it.routeName })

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
