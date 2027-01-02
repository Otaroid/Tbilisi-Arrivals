package otaroid.arrivals.widget.trips

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.data.location.LocationPermissions
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.Announced
import otaroid.arrivals.widget.domain.Cue
import otaroid.arrivals.widget.domain.cueFor
import otaroid.arrivals.widget.domain.isHolding
import otaroid.arrivals.widget.domain.leavePlan
import otaroid.arrivals.widget.domain.marginSeconds
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.model.windowAtOrAfter
import otaroid.arrivals.widget.domain.repository.Departure
import otaroid.arrivals.widget.domain.routeAt
import otaroid.arrivals.widget.domain.usecase.ArrivalsTarget
import otaroid.arrivals.widget.domain.usecase.PlannedTrip
import otaroid.arrivals.widget.domain.usecase.TrackResult
import otaroid.arrivals.widget.domain.usecase.withPositions
import otaroid.arrivals.widget.session.pollingWakeLock
import otaroid.arrivals.widget.session.releaseIfHeld
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.format.planLabel

private const val TAG = "TripWatch"
private const val POLL_MILLIS = 30_000L
private const val MINUTE_MILLIS = 60_000L

/** The planner compares every way there; the bus itself is polled far more often than that. */
private const val REPLAN_MILLIS = 5 * MINUTE_MILLIS
private const val PLAN_RETRY_MILLIS = MINUTE_MILLIS

/** After leaving: long enough to walk there and for a late bus to come. */
private const val FOLLOW_LIMIT_MILLIS = 30 * MINUTE_MILLIS

/** Two times this close are the same bus. */
private const val SAME_BUS_MILLIS = 3 * MINUTE_MILLIS

private const val BUS_MODE = "BUS"
private const val EXTRA_TRIP_ID = "tripId"

/**
 * Follows a trip's bus through its window. [TripAlerts]' alarms look at a plan every few minutes;
 * this looks at the bus itself every 30 s, so a prediction that slips is noticed while the rider
 * is still at home, and the bus is seen in, which is what the accuracy score learns from.
 *
 * It takes over from the alarms only when it can: the trip has to start with a bus at a known
 * stop, and Android has to allow the start (an exact alarm is what permits one from the
 * background). In every other case the alarms carry on alone. A safety alarm is pushed ahead of
 * every poll, so if this dies they pick the window up again.
 */
class TripWatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val tripId = intent?.getStringExtra(EXTRA_TRIP_ID)
        if (tripId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, TripAlerts.liveId(tripId), TripAlerts.liveNotification(this, "CHECKING YOUR TRIP…", ""), foregroundType(),
        )
        if (job?.isActive != true) {
            job = scope.launch {
                try {
                    watch(tripId)
                } finally {
                    stop()
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun watch(tripId: String) {
        val container = Graph.current
        val trip = trip(tripId) ?: return
        val window = trip.windowAtOrAfter(now())
        if (window == null || now() < window.startMillis - LEAD_MILLIS) {
            return TripAlerts.scheduleWindow(this, trip, now())
        }
        if (TripAlerts.departureFor(trip, window.startMillis) != null) {
            return TripAlerts.scheduleWindow(this, trip, window.endMillis)
        }
        wakeLock = pollingWakeLock(window.endMillis - now() + FOLLOW_LIMIT_MILLIS)

        var planned: PlannedTrip? = null
        var plannedAt = 0L
        var announced: Announced? = null
        while (true) {
            val now = now()
            if (trip(tripId) == null) return // removed in settings while this was running
            TripAlerts.armRetry(this, trip, now)

            val departure = TripAlerts.departureFor(trip, window.startMillis)
            if (departure != null) {
                TripAlerts.cancelAlert(this, trip)
                planned?.let { follow(trip, it, departure) }
                break
            }
            // A rider sent off in the window's last minute is still watched leaving.
            val holding = announced.isHolding(now)
            if (now >= window.endMillis && !holding) break

            val planAge = now - plannedAt
            if (!holding && planAge >= if (planned == null) PLAN_RETRY_MILLIS else REPLAN_MILLIS) {
                val fresh = container.planTrip(trip, maxOf(now, window.startMillis)).getOrNull()
                plannedAt = now
                if (fresh != null) {
                    // A metro or a walk has no bus to follow: the alarms do those as well as this.
                    if (!fresh.isFollowable) return TripAlerts.check(this, trip.id, manual = false)
                    planned = fresh
                    container.placesRepository.watchStop(fresh.boardingStopId!!)
                }
            }
            val current = planned
            if (current == null) {
                delay(POLL_MILLIS)
                continue
            }

            val look = look(current, notBeforeMillis = maxOf(now - MINUTE_MILLIS, window.startMillis))
            if (look == null) {
                // Nothing left to catch on this plan, so ask for another at the next poll.
                if (!holding) planned = null
                delay(POLL_MILLIS)
                continue
            }
            if (look.leaveAtMillis > window.endMillis && !holding) break
            announced = announce(trip, current, look, announced)
            delay(POLL_MILLIS)
        }
        TripAlerts.scheduleWindow(this, trip, window.endMillis)
    }

    /** One look at the boarding stop: which bus, when it is due, and when to leave for it. */
    private class Look(
        val leaveAtMillis: Long,
        val dueAtMillis: Long,
        /** Null when the board did not have the bus, and the times are the planner's. */
        val bus: Arrival?,
        /** When each bus of the route is due, as far as the board goes; null when it failed. */
        val dueTimes: List<Long>?,
    )

    private suspend fun look(planned: PlannedTrip, notBeforeMillis: Long): Look? {
        val container = Graph.current
        val stopId = planned.boardingStopId!!
        val boarding = planned.plan.boarding!!
        val buses = board(stopId, boarding.routeName!!)
        val at = now()
        val accuracy = container.accuracyRepository.records.first().routeAt(stopId, boarding.routeName)
        val plan = buses?.let {
            leavePlan(it, planned.plan.walkSeconds, ((notBeforeMillis - at) / 1_000).toInt()) { bus ->
                marginSeconds(bus, accuracy)
            }
        }
        val dueTimes = buses?.mapNotNull { it.dueAt(at) }
        if (plan != null) {
            return Look(at + plan.leaveInSeconds * 1_000L, plan.target.dueAt(at)!!, plan.target, dueTimes)
        }
        // The board only reaches so far ahead, and can fail; the planner's own time then stands.
        return Look(planned.plan.leaveAtMillis, boarding.startMillis, null, dueTimes)
            .takeIf { it.leaveAtMillis >= notBeforeMillis }
    }

    /** The route's arrivals with its buses found on the road; null when the board failed. */
    private suspend fun board(stopId: String, routeName: String): List<Arrival>? {
        val container = Graph.current
        val target = ArrivalsTarget(stopId, setOf(routeName))
        val state = container.loadArrivals(listOf(target), forceRefresh = true).first().arrivals
        val arrivals = (state as? ArrivalsState.Ready)?.arrivals ?: return null
        val tracked = container.trackBuses(stopId, routeName, fetched = arrivals)
        return if (tracked is TrackResult.Buses) arrivals.withPositions(routeName, tracked.buses) else arrivals
    }

    private fun announce(trip: Trip, planned: PlannedTrip, look: Look, announced: Announced?): Announced? {
        val now = now()
        val cue = cueFor(
            leaveAtMillis = look.leaveAtMillis,
            nowMillis = now,
            announced = announced,
            // A failed board says nothing about the bus, so it is taken to be still coming.
            announcedBusStillDue = announced != null &&
                look.dueTimes?.any { abs(it - announced.dueAtMillis) < SAME_BUS_MILLIS } != false,
            canSeeLeaving = LocationPermissions.hasBackground(this),
        )
        if (cue == Cue.HOLD) return announced
        val route = planned.plan.boarding!!.routeName
        val leaveClock = formatClock(look.leaveAtMillis)
        val minutes = (look.leaveAtMillis - now + MINUTE_MILLIS / 2) / MINUTE_MILLIS
        val detail = planned.liveDetail(look)
        val live = if (minutes <= 0) "LEAVE NOW · $route" else "LEAVE $leaveClock · $route"
        TripAlerts.showLive(this, trip, live, detail)
        when (cue) {
            Cue.NOW -> TripAlerts.alert(this, trip, "LEAVE NOW · $route", detail)
            Cue.SOON -> TripAlerts.alert(this, trip, "LEAVE IN $minutes MIN · $route", detail)
            Cue.MOVED -> TripAlerts.alert(
                this, trip, "LEAVE $leaveClock · $route",
                "MOVED FROM ${formatClock(announced!!.leaveAtMillis)} · $detail",
            )
            Cue.QUIET, Cue.HOLD -> return announced
        }
        return Announced(cue, look.leaveAtMillis, look.dueAtMillis, now)
    }

    /**
     * The rider is on the way. Nothing sounds any more; the line keeps the bus's time current and
     * the bus is watched until it reaches the stop, which is the moment the predictions are
     * scored against.
     */
    private suspend fun follow(trip: Trip, planned: PlannedTrip, departure: Departure) {
        val stopId = planned.boardingStopId!!
        val routeName = planned.plan.boarding!!.routeName!!
        val atStop = departure.atMillis + planned.plan.walkSeconds * 1_000L
        while (now() < departure.atMillis + FOLLOW_LIMIT_MILLIS) {
            val buses = board(stopId, routeName)
            val now = now()
            TripAlerts.armRetry(this, trip, now)
            val last = Graph.current.busObserver.lastArrivalAt(stopId, routeName)
            if (last != null && last >= atStop - MINUTE_MILLIS) return
            val next = buses.orEmpty().filter { (it.dueAt(now) ?: 0L) >= atStop - MINUTE_MILLIS }
                .minByOrNull { it.planMinutes!! }
            if (next != null) {
                TripAlerts.showLive(this, trip, "$routeName IN ${next.planLabel()}", planned.stopLine())
            }
            delay(POLL_MILLIS)
        }
    }

    private fun PlannedTrip.liveDetail(look: Look): String = listOfNotNull(
        look.bus?.let { "${it.routeName} IN ${it.planLabel()}" } ?: "DUE ${formatClock(look.dueAtMillis)}",
        stopLine(),
        "WALK ${(plan.walkSeconds + 30) / 60} MIN " + if (walkIsTimed) "TIMED" else "EST",
    ).joinToString(" · ")

    private fun PlannedTrip.stopLine(): String = "BOARD ${plan.boarding!!.fromName.uppercase()}"

    private val PlannedTrip.isFollowable: Boolean
        get() = plan.boarding?.let { it.mode == BUS_MODE && it.routeName != null } == true && boardingStopId != null

    private fun Arrival.dueAt(fetchedAtMillis: Long): Long? = planMinutes?.let { fetchedAtMillis + it * MINUTE_MILLIS }

    private suspend fun trip(id: String): Trip? =
        Graph.current.placesRepository.trips.first().firstOrNull { it.id == id }

    private fun now(): Long = Graph.current.timeProvider.nowMillis()

    private fun stop() {
        watching = null
        wakeLock.releaseIfHeld()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        watching = null
        wakeLock.releaseIfHeld()
        super.onDestroy()
    }

    companion object {
        /** The trip being watched in this process, so its own safety alarm does not start it again. */
        @Volatile
        private var watching: String? = null

        /**
         * Hands [tripId] to the service. False when it cannot run — no exact alarms, no
         * notification to show for it, another trip already being watched, or Android refusing —
         * and the alarms should go on by themselves.
         */
        fun takeOver(context: Context, tripId: String): Boolean {
            watching?.let { return it == tripId }
            if (!TripAlerts.canAlarmExactly(context)) return false
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            return try {
                ContextCompat.startForegroundService(
                    context, Intent(context, TripWatchService::class.java).putExtra(EXTRA_TRIP_ID, tripId),
                )
                watching = tripId
                true
            } catch (refused: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException, which only exists from API 31.
                Log.w(TAG, "Not allowed to watch the trip; its alarms carry on", refused)
                false
            }
        }

        private fun foregroundType(): Int =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
    }
}
