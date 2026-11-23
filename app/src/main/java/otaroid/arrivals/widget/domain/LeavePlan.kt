package otaroid.arrivals.widget.domain

import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.SoonestFirst

/** How close a fix must be to a saved place for the rider to count as "at" it. */
const val AT_PLACE_METERS = 150.0

/** A favorite this close to a place is a trip from it — the widget's own reach rule. */
const val TRIP_REACH_METERS = 1_024.0

/** Only the latest walks count, so a new route to the stop takes over within a week or two. */
const val WALK_SAMPLES_KEPT = 10

/** Slack between reaching the stop and the bus pulling in. Fixed on purpose: no setting. */
const val LEAVE_MARGIN_SECONDS = 60

private const val WALK_DETOUR_FACTOR = 1.3
private const val WALK_SPEED_MPS = 1.3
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
fun walkSeconds(timings: List<Int>, estimate: Int): Int {
    if (timings.isEmpty()) return estimate
    val sorted = timings.sorted()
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
 * First bus the rider can still make: one due no sooner than the walk plus
 * [LEAVE_MARGIN_SECONDS]. Null when nothing upcoming is reachable or no times are known.
 */
fun leavePlan(arrivals: List<Arrival>, walkSeconds: Int): LeavePlan? {
    val timed = arrivals.filter { it.waitMinutes != null }.sortedWith(SoonestFirst)
    val needed = walkSeconds + LEAVE_MARGIN_SECONDS
    val index = timed.indexOfFirst { it.waitMinutes!! * 60 >= needed }
    if (index < 0) return null
    val target = timed[index]
    return LeavePlan(
        target = target,
        leaveInSeconds = target.waitMinutes!! * 60 - needed,
        next = timed.getOrNull(index + 1),
    )
}
