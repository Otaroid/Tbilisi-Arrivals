package otaroid.arrivals.widget.domain.model

/** One way from A to B, as the TTC planner lays it out: walk, ride, walk… */
data class Itinerary(
    val startMillis: Long,
    val endMillis: Long,
    val legs: List<Leg>,
)

data class Leg(
    /** `WALK`, `BUS`, `SUBWAY`, `GONDOLA`. */
    val mode: String,
    val routeName: String?,
    val fromName: String,
    val from: Coordinates,
    val startMillis: Long,
    val endMillis: Long,
    val isRealtime: Boolean,
) {
    val isTransit: Boolean get() = mode != "WALK"
    val durationSeconds: Int get() = ((endMillis - startMillis) / 1_000).toInt()
}

/** The first ride — where the rider has to be on time. */
val Itinerary.boardingLeg: Leg? get() = legs.firstOrNull { it.isTransit }

/** `306 → M1`: the rides, in order. */
val Itinerary.routeSummary: String
    get() = legs.filter { it.isTransit }.joinToString(" → ") {
        val name = it.routeName.orEmpty()
        if (it.mode == "SUBWAY") "M$name" else name
    }.ifEmpty { "WALK" }
