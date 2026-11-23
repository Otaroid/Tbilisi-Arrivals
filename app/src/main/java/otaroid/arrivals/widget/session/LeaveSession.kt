package otaroid.arrivals.widget.session

import otaroid.arrivals.widget.domain.LeavePlan
import otaroid.arrivals.widget.domain.leavePlan
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.SoonestFirst
import otaroid.arrivals.widget.domain.usecase.Walk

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
) {
    val isWalking: Boolean get() = walkStartedAtMillis != null

    private val ready: List<Arrival>? get() = (arrivals as? ArrivalsState.Ready)?.arrivals

    val plan: LeavePlan? get() = walk?.let { walk -> ready?.let { leavePlan(it, walk.seconds) } }

    /** The big line: what to do now. */
    fun headline(nowMillis: Long): String {
        val arrivals = ready ?: return if (arrivals is ArrivalsState.Loading) "LOADING…" else "NO DATA"
        if (isWalking || walk == null) {
            val next = (plan?.target ?: arrivals.filter { it.waitMinutes != null }.minWithOrNull(SoonestFirst))
                ?: return "NO ARRIVALS"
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
