package otaroid.arrivals.widget.domain

import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.BusRecord
import otaroid.arrivals.widget.domain.model.OverallAccuracy
import otaroid.arrivals.widget.domain.model.RouteAccuracy

/** Fewer arrivals than this is an anecdote: the route keeps the fixed margin and shows no score. */
const val ENOUGH_ARRIVALS = 10

/** A pace needs fewer: it is only trusted to say a bus is nowhere near, not to the second. */
private const val ENOUGH_PACES = 3

/** Per (stop, route), newest first: enough for a 1-in-10 to mean something, short enough to forget. */
private const val SCORED_KEPT = 30
private const val UNSCORED_KEPT = 10

/** One bus in this many may beat the rider to the stop — "catch 9 of 10". */
private const val MISS_ONE_IN = 10

/** Arrivals are seen to half a poll, so a margin is never cut finer than that. */
private const val MARGIN_SLACK_SECONDS = 30

/** However late a route runs, no more than this is bet on it; however early, no more is waited. */
private const val MIN_MARGIN_SECONDS = -3 * 60
private const val MAX_MARGIN_SECONDS = 5 * 60

/** What each (stop, route) has shown so far, best-known first. */
fun List<BusRecord>.byRoute(): List<RouteAccuracy> =
    groupBy { it.stopId to it.routeName }.map { (_, records) ->
        val lates = records.mapNotNull { it.lateSeconds }
        RouteAccuracy(
            stopId = records.first().stopId,
            stopName = records.last().stopName,
            routeName = records.first().routeName,
            readings = records.sumOf { it.readings },
            onTime = records.sumOf { it.onTime },
            arrivals = lates.size,
            ghosts = records.count { !it.arrived },
            usualLateSeconds = lates.medianOrNull(),
            marginSeconds = learnedMargin(lates),
            positionMarginSeconds = learnedMargin(records.mapNotNull { it.positionLateSeconds }),
            metersPerMinute = records.mapNotNull { it.metersPerMinute }
                .takeIf { it.size >= ENOUGH_PACES }?.medianOrNull(),
        )
    }.sortedByDescending { it.arrivals + it.ghosts }

fun List<BusRecord>.routeAt(stopId: String, routeName: String): RouteAccuracy? =
    filter { it.stopId == stopId && it.routeName == routeName }.byRoute().firstOrNull()

fun List<RouteAccuracy>.overall(): OverallAccuracy = OverallAccuracy(
    readings = sumOf { it.readings },
    onTime = sumOf { it.onTime },
    arrivals = sumOf { it.arrivals },
    ghosts = sumOf { it.ghosts },
)

/**
 * The slack that would have caught nine of every ten of these buses: the one-in-ten earliest sets
 * it. Negative when even that one came late — then the rider can leave after the "right" time.
 */
internal fun learnedMargin(lateSeconds: List<Int>): Int? {
    if (lateSeconds.size < ENOUGH_ARRIVALS) return null
    val earliest = lateSeconds.sorted()[lateSeconds.size / MISS_ONE_IN]
    return (MARGIN_SLACK_SECONDS - earliest).coerceIn(MIN_MARGIN_SECONDS, MAX_MARGIN_SECONDS)
}

/**
 * The margin to leave with for [bus], given what its route has shown ([accuracy]). The margin
 * comes from whichever source the bus is planned by; a timetable time was never measured, so it
 * keeps the fixed one.
 */
fun marginSeconds(bus: Arrival, accuracy: RouteAccuracy?): Int {
    if (!bus.isRealtime) return LEAVE_MARGIN_SECONDS
    val learned = if (bus.isDisputed) accuracy?.positionMarginSeconds else accuracy?.marginSeconds
    return learned ?: LEAVE_MARGIN_SECONDS
}

/** Drops each route's oldest records. Unscored ones only carry a pace, so they get fewer places. */
fun List<BusRecord>.trimmed(): List<BusRecord> =
    groupBy { Triple(it.stopId, it.routeName, it.readings > 0) }
        .flatMap { (key, records) ->
            records.sortedBy { it.endedAtMillis }.takeLast(if (key.third) SCORED_KEPT else UNSCORED_KEPT)
        }
        .sortedBy { it.endedAtMillis }
