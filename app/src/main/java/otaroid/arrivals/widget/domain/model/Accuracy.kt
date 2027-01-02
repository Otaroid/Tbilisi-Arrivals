package otaroid.arrivals.widget.domain.model

/**
 * How one bus turned out against what was said about it. Written once, when the bus reached the
 * stop or was given up on.
 */
data class BusRecord(
    val stopId: String,
    val stopName: String,
    val routeName: String,
    val endedAtMillis: Long,
    /** False for a ghost: shown live, then gone from the road before it reached the stop. */
    val arrived: Boolean,
    /** Live gateway predictions scored, and how many were close enough to count as right. */
    val readings: Int,
    val onTime: Int,
    /** Median of actual minus predicted, positive when the bus came later. Null when unscored. */
    val lateSeconds: Int? = null,
    /** The same for the estimate made from the bus's position. */
    val positionLateSeconds: Int? = null,
    /** How fast the bus covered the route to the stop, its halts included. */
    val metersPerMinute: Int? = null,
)

/** What a route's records at one stop add up to. */
data class RouteAccuracy(
    val stopId: String,
    val stopName: String,
    val routeName: String,
    val readings: Int,
    val onTime: Int,
    /** Buses that were predicted and came. */
    val arrivals: Int,
    /** Buses that were predicted and never came. */
    val ghosts: Int,
    val usualLateSeconds: Int?,
    /** Learned margins, null until there are enough arrivals to trust one. */
    val marginSeconds: Int?,
    val positionMarginSeconds: Int?,
    val metersPerMinute: Int?,
)

/** Every route together. */
data class OverallAccuracy(val readings: Int, val onTime: Int, val arrivals: Int, val ghosts: Int)
