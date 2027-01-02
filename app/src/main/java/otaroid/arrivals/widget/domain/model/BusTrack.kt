package otaroid.arrivals.widget.domain.model

/** One direction of a route: its stops in the order a bus calls at them, and the road it takes. */
data class RoutePattern(val suffix: String, val stops: List<Stop>, val path: List<Coordinates>)

/** A route as the tracker follows it: only the patterns that call at the rider's stop. */
data class TrackedRoute(val routeId: String, val shortName: String, val patterns: List<RoutePattern>)

/** Where the gateway last saw a bus. [nextStopId] is the stop it is heading for on [patternSuffix]. */
data class VehiclePosition(
    val vehicleId: String,
    val coordinates: Coordinates,
    val nextStopId: String,
    val patternSuffix: String,
)

/**
 * A bus still on its way to the rider's stop. [stopsAway] is 1 when the rider's stop is its next;
 * [metersAway] is measured along the route, not as the crow flies. [waitMinutes] is the gateway's
 * own estimate, when it could be matched to this bus.
 */
data class ApproachingBus(
    val vehicleId: String,
    val coordinates: Coordinates,
    val stopsAway: Int,
    val metersAway: Int,
    val waitMinutes: Int? = null,
    /** Minutes worked out from [metersAway] and the route's measured pace, once there is one. */
    val positionMinutes: Int? = null,
)
