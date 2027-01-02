package otaroid.arrivals.widget.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.BusRecord

private const val MINUTE_MILLIS = 60_000L

/** Predictions are scored this far ahead: nearer is the bus in sight, further is not yet a plan. */
private val SCORED_MINUTES = 3..15

/** A prediction this close to the truth was right. */
private const val ON_TIME_SECONDS = 120

/** One reading per bus this often, however fast it is polled, so two pollers weigh the same as one. */
private const val READING_GAP_MILLIS = 25_000L

/** Polls further apart than this leave a hole: what happened in it cannot be timed. */
private const val MAX_POLL_GAP_MILLIS = 90_000L

/** A bus off the feed this long, polls unbroken, is not a GPS dropout. */
private const val GHOST_MILLIS = 3 * MINUTE_MILLIS

/** Last seen this close to the stop and then gone — off the end of the line, usually — it got there. */
private const val ARRIVING_METERS = 300

/** A bus this many stops further off than a poll ago has been past the stop and come round again. */
private const val LAP_STOPS = 3

/** Less ground or time than this says more about one traffic light than about a route. */
private const val MIN_PACE_METERS = 500
private const val MIN_PACE_MILLIS = 2 * MINUTE_MILLIS
private const val MIN_LIVE_PACE_MILLIS = 3 * MINUTE_MILLIS

/** 1.8 to 54 km/h. Outside it, the positions are wrong rather than the traffic unusual. */
private val PLAUSIBLE_PACE = 30..900

/** A bus that has moved less than this may still be waiting at the start of its route. */
private const val MOVING_METERS = 100

/** Something said about a bus at [atMillis]: [minutes] to go. */
data class RunReading(val atMillis: Long, val minutes: Int)

/** One bus on its way to one stop, from the poll it was first seen moving off at. */
data class BusRun(
    val vehicleId: String,
    val firstAtMillis: Long,
    val firstMeters: Int,
    val lastAtMillis: Long,
    val lastMeters: Int,
    val lastStopsAway: Int,
    val predictions: List<RunReading> = emptyList(),
    val estimates: List<RunReading> = emptyList(),
) {
    /** Metres a minute so far, once the bus has gone far enough for long enough to have one. */
    val livePace: Int?
        get() = pace(firstMeters - lastMeters, lastAtMillis - firstAtMillis, MIN_LIVE_PACE_MILLIS)

    val hasMoved: Boolean get() = firstMeters - lastMeters >= MOVING_METERS
}

/** Every bus being followed to one stop on one route, as of the poll at [polledAtMillis]. */
data class RunLog(val runs: List<BusRun> = emptyList(), val polledAtMillis: Long? = null)

/** How a run ended: [atMillis] is when the bus reached the stop, or was last seen for a ghost. */
data class FinishedRun(val run: BusRun, val atMillis: Long, val arrived: Boolean)

/**
 * One poll's worth of news. [approaching] is every bus still coming, [passed] the ones that have
 * gone by. Buses are followed by vehicle id, never by their predicted time: a prediction that
 * jumps from 3 to 10 minutes is the same bus running late, and that is exactly what is measured.
 *
 * Only clear endings are reported. A bus lost in a hole between polls, or lost one stop away but
 * not quite there, is dropped rather than guessed at.
 */
fun RunLog.polled(
    approaching: List<ApproachingBus>,
    passed: Set<String>,
    atMillis: Long,
): Pair<RunLog, List<FinishedRun>> {
    val unbroken = polledAtMillis != null && atMillis - polledAtMillis <= MAX_POLL_GAP_MILLIS
    val seen = approaching.associateBy { it.vehicleId }
    val finished = mutableListOf<FinishedRun>()
    val kept = runs.mapNotNull { run ->
        // Between two polls, so halfway is never more than half a poll out.
        val between = (run.lastAtMillis + atMillis) / 2
        val timed = atMillis - run.lastAtMillis <= MAX_POLL_GAP_MILLIS
        val bus = seen[run.vehicleId]
        when {
            bus != null && bus.stopsAway >= run.lastStopsAway + LAP_STOPS -> {
                if (timed && run.lastStopsAway == 1) finished += FinishedRun(run, between, arrived = true)
                null
            }
            bus != null -> run.seen(bus, atMillis)
            run.vehicleId in passed -> {
                if (timed) finished += FinishedRun(run, between, arrived = true)
                null
            }
            !unbroken -> null
            run.lastStopsAway == 1 -> {
                if (timed && run.lastMeters <= ARRIVING_METERS) finished += FinishedRun(run, between, arrived = true)
                null
            }
            atMillis - run.lastAtMillis >= GHOST_MILLIS -> {
                finished += FinishedRun(run, run.lastAtMillis, arrived = false)
                null
            }
            else -> run
        }
    }
    val following = kept.mapTo(HashSet()) { it.vehicleId }
    val started = approaching.filter { it.vehicleId !in following }.map { bus ->
        BusRun(bus.vehicleId, atMillis, bus.metersAway, atMillis, bus.metersAway, bus.stopsAway).seen(bus, atMillis)
    }
    return RunLog(kept + started, atMillis) to finished
}

/** The clock on a run starts when the bus does: standing at the terminus is not its pace. */
private fun BusRun.seen(bus: ApproachingBus, atMillis: Long): BusRun = copy(
    firstAtMillis = if (firstMeters - bus.metersAway >= MOVING_METERS) firstAtMillis else atMillis,
    lastAtMillis = atMillis,
    lastMeters = bus.metersAway,
    lastStopsAway = bus.stopsAway,
    predictions = predictions.plusReading(bus.waitMinutes, atMillis),
)

private fun List<RunReading>.plusReading(minutes: Int?, atMillis: Long): List<RunReading> = when {
    minutes == null || minutes !in SCORED_MINUTES -> this
    lastOrNull()?.let { atMillis - it.atMillis < READING_GAP_MILLIS } == true -> this
    else -> this + RunReading(atMillis, minutes)
}

/**
 * Minutes to the stop by where the bus is: its distance at [routePace], or at its own pace so far
 * while the route has none. Null without either — and for a bus that has not moved yet when that
 * would make it *sooner* than [gatewayMinutes]: it may be waiting for its departure time, which
 * the gateway knows and its position does not.
 */
fun BusRun.positionMinutes(routePace: Int?, gatewayMinutes: Int?): Int? {
    val pace = routePace ?: livePace ?: return null
    val minutes = (lastMeters.toDouble() / pace).roundToInt()
    return minutes.takeIf { hasMoved || (gatewayMinutes != null && minutes > gatewayMinutes) }
}

/** Files the position estimates shown for this poll, to be scored like the gateway's own. */
fun RunLog.withEstimates(minutesByVehicle: Map<String, Int?>, atMillis: Long): RunLog = copy(
    runs = runs.map { run ->
        run.copy(estimates = run.estimates.plusReading(minutesByVehicle[run.vehicleId], atMillis))
    },
)

/** What the run is worth remembering for; null when nothing was predicted and no pace was seen. */
fun FinishedRun.toRecord(stopId: String, stopName: String, routeName: String): BusRecord? {
    val errors = if (arrived) run.predictions.errorsAgainst(atMillis) else emptyList()
    val pace = if (arrived) pace(run.firstMeters, atMillis - run.firstAtMillis, MIN_PACE_MILLIS) else null
    if (run.predictions.isEmpty() && pace == null) return null
    return BusRecord(
        stopId = stopId,
        stopName = stopName,
        routeName = routeName,
        endedAtMillis = atMillis,
        arrived = arrived,
        readings = run.predictions.size,
        onTime = errors.count { abs(it) <= ON_TIME_SECONDS },
        lateSeconds = errors.medianOrNull(),
        positionLateSeconds = if (arrived) run.estimates.errorsAgainst(atMillis).medianOrNull() else null,
        metersPerMinute = pace,
    )
}

private fun List<RunReading>.errorsAgainst(arrivedAtMillis: Long): List<Int> =
    map { ((arrivedAtMillis - it.atMillis - it.minutes * MINUTE_MILLIS) / 1_000).toInt() }

private fun pace(meters: Int, millis: Long, minMillis: Long): Int? {
    if (meters < MIN_PACE_METERS || millis < minMillis) return null
    return (meters * MINUTE_MILLIS / millis).toInt().takeIf { it in PLAUSIBLE_PACE }
}
