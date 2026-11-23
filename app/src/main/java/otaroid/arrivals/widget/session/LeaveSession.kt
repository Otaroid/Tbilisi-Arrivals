package otaroid.arrivals.widget.session

import otaroid.arrivals.widget.domain.LeavePlan
import otaroid.arrivals.widget.domain.leavePlan
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.SoonestFirst
import otaroid.arrivals.widget.domain.usecase.Reading
import otaroid.arrivals.widget.domain.usecase.Walk

/** Two minutes of 30 s polls: enough for a trend, short enough to forget a bus that went. */
private const val TRAIL_LENGTH = 5

/** A wait that grows by more than this between polls is the next bus, not this one running late. */
private const val NEXT_BUS_JUMP_MINUTES = 3

/**
 * A rider-started `GO`: one stop polled until the rider leaves, then the walk timed until
 * they arrive. Lives only in memory — the service owns it; the notification and the app's
 * dialog are two views of it.
 */
data class LeaveSession(
    val stopId: String,
    val stopName: String,
    /** Null without a location fix: then there is only the next bus to show. */
    val walk: Walk?,
    val arrivals: ArrivalsState,
    val fetchedAtMillis: Long,
    val startedAtMillis: Long,
    /** Set once the rider taps START WALK. */
    val walkStartedAtMillis: Long? = null,
    /** Each route's next bus over the last few polls, per direction — what the second opinion reads. */
    val trail: Map<String, List<Reading>> = emptyMap(),
) {
    val isWalking: Boolean get() = walkStartedAtMillis != null

    private val ready: List<Arrival>? get() = (arrivals as? ArrivalsState.Ready)?.arrivals

    val plan: LeavePlan? get() = walk?.let { walk -> ready?.let { leavePlan(it, walk.seconds) } }

    /** The bus this session is about: the planned one, else simply the next due. */
    val trackedBus: Arrival?
        get() = plan?.target ?: ready?.filter { it.waitMinutes != null }?.minWithOrNull(SoonestFirst)

    /** The readings behind [bus]: its route, in its direction. */
    fun trailOf(bus: Arrival): List<Reading> = trail[bus.trailKey].orEmpty()

    /** [arrivals] as one more poll, fetched at [atMillis]. */
    fun polled(arrivals: ArrivalsState, atMillis: Long): LeaveSession =
        copy(arrivals = arrivals, fetchedAtMillis = atMillis, trail = trail.recorded(arrivals, atMillis))

    /** The big line: what to do now. */
    fun headline(nowMillis: Long): String {
        val arrivals = ready ?: return if (arrivals is ArrivalsState.Loading) "LOADING…" else "NO DATA"
        if (isWalking || walk == null) {
            val next = trackedBus ?: return "NO ARRIVALS"
            val prefix = if (isWalking) "WALKING · " else "NEXT "
            return "$prefix${next.routeName} IN ${minutesLeft(next.waitMinutes!! * 60, nowMillis)} MIN"
        }
        val plan = plan ?: return "NO BUS YOU CAN MAKE"
        val minutes = minutesLeft(plan.leaveInSeconds, nowMillis)
        return if (minutes == 0) "LEAVE NOW · ${plan.target.routeName}" else "LEAVE IN $minutes MIN · ${plan.target.routeName}"
    }

    /** The small line: why — bus, walk, and the fallback bus. */
    fun detail(): String = listOfNotNull(
        plan?.target?.let { "${it.routeName} IN ${it.waitMinutes} MIN" + if (it.isRealtime) "" else " SCHED" },
        walk?.let { "WALK ${(it.seconds + 30) / 60} MIN " + if (it.isLearned) "TIMED" else "EST" },
        plan?.next?.let { "THEN ${it.routeName} IN ${it.waitMinutes}" },
    ).joinToString(" · ")

    /** Counted from the fetch, so the line keeps moving between polls. */
    private fun minutesLeft(secondsAtFetch: Int, nowMillis: Long): Int =
        ((secondsAtFetch - (nowMillis - fetchedAtMillis) / 1_000) / 60).toInt().coerceAtLeast(0)
}

/**
 * Adds one poll to each route's trail. A failed poll adds nothing, and a route's trail starts
 * over when its wait jumps up — that bus has gone and the next is being tracked.
 */
internal fun Map<String, List<Reading>>.recorded(
    arrivals: ArrivalsState,
    atMillis: Long,
): Map<String, List<Reading>> {
    val ready = (arrivals as? ArrivalsState.Ready)?.arrivals ?: return this
    return ready.mapNotNull { arrival -> arrival.waitMinutes?.let { arrival.trailKey to it } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (key, waits) ->
            val minutes = waits.min()
            val previous = this[key].orEmpty()
            val sameBus = previous.lastOrNull()?.let { minutes <= it.minutes + NEXT_BUS_JUMP_MINUTES } ?: false
            ((if (sameBus) previous else emptyList()) + Reading(atMillis, minutes)).takeLast(TRAIL_LENGTH)
        }
}

/** A route can call at one stop in both directions; each direction's bus is its own trail. */
private val Arrival.trailKey: String get() = "$routeName→$headsign"
