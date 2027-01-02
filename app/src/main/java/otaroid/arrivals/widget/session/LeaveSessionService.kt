package otaroid.arrivals.widget.session

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.R
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.byRoute
import otaroid.arrivals.widget.domain.isUsableWalk
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.usecase.ArrivalsTarget
import otaroid.arrivals.widget.domain.usecase.TrackResult
import otaroid.arrivals.widget.domain.usecase.withPositions
import otaroid.arrivals.widget.ui.MainActivity

private const val POLL_MILLIS = 30_000L
private const val PLANNING_LIMIT_MILLIS = 20 * 60_000L
private const val WALKING_LIMIT_MILLIS = 30 * 60_000L
private const val WAITING_LIMIT_MILLIS = 20 * 60_000L
private const val WAKE_LIMIT_MILLIS = PLANNING_LIMIT_MILLIS + WALKING_LIMIT_MILLIS + WAITING_LIMIT_MILLIS
private const val CHANNEL_ID = "leave"
private const val NOTIFICATION_ID = 1

/**
 * Runs a [LeaveSession]: polls one stop every 30 s and keeps an ongoing notification on
 * `LEAVE IN N MIN`, then times the walk, then sees the bus in. It follows the buses themselves,
 * not just their predicted times — that is what the leave time is checked against, and seeing
 * them arrive is what the accuracy score is made of. A foreground service only because the rider started
 * it and is watching it — `specialUse`, since `shortService` is cut off after three minutes.
 */
class LeaveSessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        scope.launch {
            Graph.current.leaveSession.filterNotNull().collect { notify(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_GO -> intent.getStringExtra(EXTRA_STOP_ID)?.let(::go) ?: finish()
            ACTION_WALK -> Graph.current.leaveSession.update {
                it?.copy(walkStartedAtMillis = Graph.current.timeProvider.nowMillis())
            }
            ACTION_ARRIVED -> arrived()
            else -> finish()
        }
        return START_NOT_STICKY
    }

    private fun go(stopId: String) {
        // Within seconds of startForegroundService, before anything slow.
        ServiceCompat.startForeground(this, NOTIFICATION_ID, placeholder(), foregroundType())
        pollJob?.cancel()
        wakeLock.releaseIfHeld()
        wakeLock = pollingWakeLock(WAKE_LIMIT_MILLIS)
        pollJob = scope.launch { poll(stopId) }
    }

    private suspend fun poll(stopId: String) {
        val container = Graph.current
        val favorite = container.favoritesRepository.favorites.first().firstOrNull { it.id == stopId }
        val now = container.timeProvider.nowMillis()
        container.leaveSession.value = LeaveSession(
            stopId = stopId,
            stopName = favorite?.displayName ?: stopId,
            walk = container.resolveWalk(container.locationRepository.currentCoordinates(), stopId),
            arrivals = ArrivalsState.Loading,
            fetchedAtMillis = now,
            startedAtMillis = now,
        )
        val target = ArrivalsTarget(stopId, favorite?.routeFilter.orEmpty())
        while (true) {
            val arrivals = container.loadArrivals(listOf(target), forceRefresh = true).first().arrivals
            val fetchedAt = container.timeProvider.nowMillis()
            val accuracy = container.accuracyRepository.records.first()
                .filter { it.stopId == stopId }.byRoute().associateBy { it.routeName }
            // The board first, the buses behind it: positions are more requests, and the rider
            // should not look at LOADING for them.
            container.leaveSession.update {
                it?.polled(arrivals, fetchedAt)?.copy(accuracy = accuracy)?.withRoutesToFollow()
            }
            val followed = container.leaveSession.value?.followed ?: return
            if (arrivals is ArrivalsState.Ready) {
                val placed = arrivals.arrivals.placed(stopId, followed)
                container.leaveSession.update { it?.copy(arrivals = ArrivalsState.Ready(placed)) }
            }
            val session = container.leaveSession.value ?: return
            // A walk nobody stopped is not a timing worth keeping, so it is dropped here.
            if (session.isOver(fetchedAt)) return finish()
            delay(POLL_MILLIS)
        }
    }

    /** The board with every followed route's buses found on the road and timed by position. */
    private suspend fun List<Arrival>.placed(stopId: String, routes: List<String>): List<Arrival> {
        val results = coroutineScope {
            routes.map { route -> async { route to Graph.current.trackBuses(stopId, route, fetched = this@placed) } }
                .awaitAll()
        }
        return results.fold(this) { board, (route, result) ->
            if (result is TrackResult.Buses) board.withPositions(route, result.buses) else board
        }
    }

    /** Out of time for its stage, or — at the stop — one of the followed buses has come. */
    private suspend fun LeaveSession.isOver(nowMillis: Long): Boolean {
        val arrivedAt = arrivedAtMillis
        return when {
            arrivedAt != null -> nowMillis - arrivedAt > WAITING_LIMIT_MILLIS || followed.isEmpty() ||
                followed.any { (Graph.current.busObserver.lastArrivalAt(stopId, it) ?: 0L) > arrivedAt }
            walkStartedAtMillis != null -> nowMillis - walkStartedAtMillis > WALKING_LIMIT_MILLIS
            else -> nowMillis - startedAtMillis > PLANNING_LIMIT_MILLIS
        }
    }

    private fun arrived() {
        val container = Graph.current
        val session = container.leaveSession.value
        val place = session?.walk?.place
        val startedAt = session?.walkStartedAtMillis
        if (place != null && startedAt != null) {
            val seconds = ((container.timeProvider.nowMillis() - startedAt) / 1_000).toInt()
            // The rider may cancel the next moment, so the write rides on the app's scope.
            if (isUsableWalk(seconds)) {
                container.applicationScope.launch {
                    container.placesRepository.recordWalk(place.id, session.stopId, seconds)
                }
            }
        }
        // With no live bus to follow there is nothing left to see: the timetable is all there is.
        if (session == null || session.followed.isEmpty()) return finish()
        container.leaveSession.update { it?.copy(arrivedAtMillis = container.timeProvider.nowMillis()) }
    }

    private fun finish() {
        Graph.current.leaveSession.value = null
        pollJob?.cancel()
        wakeLock.releaseIfHeld()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock.releaseIfHeld()
        Graph.current.leaveSession.value = null
        super.onDestroy()
    }

    private fun notify(session: LeaveSession) {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        val builder = builder()
            .setContentTitle(session.headline(Graph.current.timeProvider.nowMillis()))
            .setContentText(session.detail().ifEmpty { session.stopName.uppercase() })
            .setSubText(session.stopName.uppercase())
        if (session.isWalking) {
            builder.setWhen(session.walkStartedAtMillis!!).setUsesChronometer(true).setShowWhen(true)
            builder.addAction(0, "ARRIVED", serviceIntent(ACTION_ARRIVED))
        } else if (!session.isWaiting) {
            builder.addAction(0, "START WALK", serviceIntent(ACTION_WALK))
        }
        builder.addAction(0, if (session.isWaiting) "DONE" else "CANCEL", serviceIntent(ACTION_CANCEL))
        @Suppress("MissingPermission") // checked by areNotificationsEnabled above
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, builder.build())
    }

    private fun placeholder() = builder().setContentTitle("LOADING…").build()

    private fun builder(): NotificationCompat.Builder {
        ensureChannel(this)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bus_pin)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
    }

    private fun serviceIntent(action: String): PendingIntent = PendingIntent.getService(
        this,
        action.hashCode(),
        Intent(this, LeaveSessionService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_GO = "otaroid.arrivals.widget.session.GO"
        const val ACTION_WALK = "otaroid.arrivals.widget.session.WALK"
        const val ACTION_ARRIVED = "otaroid.arrivals.widget.session.ARRIVED"
        const val ACTION_CANCEL = "otaroid.arrivals.widget.session.CANCEL"
        private const val EXTRA_STOP_ID = "stopId"

        fun goIntent(context: Context, stopId: String): Intent =
            Intent(context, LeaveSessionService::class.java)
                .setAction(ACTION_GO)
                .putExtra(EXTRA_STOP_ID, stopId)

        /** For the app's own buttons; the service is already running when these are shown. */
        fun send(context: Context, action: String) {
            context.startService(Intent(context, LeaveSessionService::class.java).setAction(action))
        }

        private fun foregroundType(): Int =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }

        private fun ensureChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "When to leave", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }
}
