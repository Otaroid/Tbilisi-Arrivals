package otaroid.arrivals.widget.domain

import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.Leg
import otaroid.arrivals.widget.domain.model.Place

/** How close a fix must be to a saved place for the rider to count as "at" it. */
const val AT_PLACE_METERS = 150.0

/** A favorite this close to a place is a trip from it — the widget's own reach rule. */
const val TRIP_REACH_METERS = 1_024.0

/** Only the latest walks count, so a new route to the stop takes over within a week or two. */
const val WALK_SAMPLES_KEPT = 10

/**
 * Slack between reaching the stop and the bus pulling in, until a route has shown enough
 * arrivals to have a margin of its own — see [marginSeconds]. No setting, on purpose.
 */
const val LEAVE_MARGIN_SECONDS = 60

private const val WALK_DETOUR_FACTOR = 1.3
internal const val WALK_SPEED_MPS = 1.3
private const val MIN_WALK_SECONDS = 30
private const val MAX_WALK_SECONDS = 30 * 60

/** Straight line stretched for streets, at an everyday walking pace. */
fun estimatedWalkSeconds(from: Coordinates, to: Coordinates): Int =
    (from.distanceTo(to) * WALK_DETOUR_FACTOR / WALK_SPEED_MPS).roundToInt()

/** A stopwatch reading worth keeping: not a mis-tap, not a walk the rider forgot to stop. */
fun isUsableWalk(seconds: Int): Boolean = seconds in MIN_WALK_SECONDS..MAX_WALK_SECONDS

/** Appends [seconds] and keeps only the last [WALK_SAMPLES_KEPT]. */
fun List<Int>.plusWalk(seconds: Int): List<Int> = (this + seconds).takeLast(WALK_SAMPLES_KEPT)

/** Median of the timed walks — one coffee stop does not move it — else the estimate. */
fun walkSeconds(timings: List<Int>, estimate: Int): Int = timings.medianOrNull() ?: estimate

internal fun List<Int>.medianOrNull(): Int? {
    if (isEmpty()) return null
    val sorted = sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
}

/** The saved place the rider is standing at, if any. */
fun List<Place>.placeAt(fix: Coordinates): Place? =
    map { it to it.coordinates.distanceTo(fix) }
        .filter { it.second <= AT_PLACE_METERS }
        .minByOrNull { it.second }
        ?.first

/** Key a walk's timings are filed under. */
fun walkKey(placeId: String, stopId: String): String = "$placeId|$stopId"

/**
 * When to leave for a bus. [leaveInSeconds] counts from the moment the arrivals were fetched.
 * [next] is the bus after [target], the fallback if the rider misses the window.
 */
data class LeavePlan(
    val target: Arrival,
    val leaveInSeconds: Int,
    val next: Arrival?,
)

/**
 * First bus the rider can still make: one due no sooner than the walk plus its own margin
 * ([marginFor]). Times are [Arrival.planMinutes], so a bus whose position disagrees with the
 * gateway is planned by its position. [notBeforeSeconds] is the earliest the rider would leave;
 * slightly negative keeps the bus whose leave time is this very minute. Null when nothing
 * upcoming is reachable or no times are known.
 */
fun leavePlan(
    arrivals: List<Arrival>,
    walkSeconds: Int,
    notBeforeSeconds: Int = 0,
    marginFor: (Arrival) -> Int = { LEAVE_MARGIN_SECONDS },
): LeavePlan? {
    val timed = arrivals.filter { it.planMinutes != null }.sortedBy { it.planMinutes }
    val leaveIn = { bus: Arrival -> bus.planMinutes!! * 60 - walkSeconds - marginFor(bus) }
    val index = timed.indexOfFirst { leaveIn(it) >= notBeforeSeconds }
    if (index < 0) return null
    val target = timed[index]
    return LeavePlan(
        target = target,
        leaveInSeconds = leaveIn(target),
        next = timed.getOrNull(index + 1),
    )
}

/**
 * The geofences fire at their edges, not at the door or the stop, so the walk across both
 * radii is added back to the time between them.
 */
fun fenceWalkSeconds(elapsedMillis: Long, placeRadiusMeters: Double, stopRadiusMeters: Double): Int =
    (elapsedMillis / 1_000 + (placeRadiusMeters + stopRadiusMeters) / WALK_SPEED_MPS).roundToInt()

/**
 * The plan for one trip: which itinerary, and when to leave for it. [walkSeconds] is the
 * rider's own walk to [boarding], not the planner's guess.
 */
data class TripPlan(
    val itinerary: Itinerary,
    val boarding: Leg?,
    val walkSeconds: Int,
    val leaveAtMillis: Long,
)

/**
 * The best itinerary the rider can still make: earliest arrival, and of those the one that
 * lets them leave latest. The leave time comes from the first ride's departure minus the
 * rider's walk ([walkFor], null = trust the planner's) and the route's margin ([marginFor]); a
 * walk-only itinerary leaves when the planner says.
 */
fun List<Itinerary>.bestPlan(
    nowMillis: Long,
    marginFor: (Itinerary) -> Int = { LEAVE_MARGIN_SECONDS },
    walkFor: (Itinerary) -> Int?,
): TripPlan? = mapNotNull { itinerary ->
    val boarding = itinerary.legs.firstOrNull { it.isTransit }
    val plannerWalk = itinerary.legs.takeWhile { !it.isTransit }.sumOf { it.durationSeconds }
    val walk = walkFor(itinerary) ?: plannerWalk
    val leaveAt = if (boarding == null) {
        itinerary.startMillis
    } else {
        boarding.startMillis - (walk + marginFor(itinerary)) * 1_000L
    }
    // Up to a minute late is still on time — that is what the margin is for — and the alarm
    // set for leave time fires a few seconds after it, so without this the plan it was set for
    // has always just gone.
    TripPlan(itinerary, boarding, walk, leaveAt).takeIf { leaveAt >= nowMillis - LEAVE_MARGIN_SECONDS * 1_000L }
}.minWithOrNull(compareBy<TripPlan> { it.itinerary.endMillis }.thenByDescending { it.leaveAtMillis })
