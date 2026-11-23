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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.R
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.isUsableWalk
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.usecase.ArrivalsTarget
import otaroid.arrivals.widget.ui.MainActivity

private const val POLL_MILLIS = 30_000L
private const val PLANNING_LIMIT_MILLIS = 20 * 60_000L
private const val WALKING_LIMIT_MILLIS = 30 * 60_000L
private const val CHANNEL_ID = "leave"
private const val NOTIFICATION_ID = 1

/**
 * Runs a [LeaveSession]: polls one stop every 30 s and keeps an ongoing notification on
 * `LEAVE IN N MIN`, then times the walk. A foreground service only because the rider started
 * it and is watching it — `specialUse`, since `shortService` is cut off after three minutes.
 */
class LeaveSessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null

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
            container.leaveSession.update { it?.copy(arrivals = arrivals, fetchedAtMillis = fetchedAt) }
            val session = container.leaveSession.value ?: return
            val expired = session.walkStartedAtMillis?.let { fetchedAt - it > WALKING_LIMIT_MILLIS }
                ?: (fetchedAt - session.startedAtMillis > PLANNING_LIMIT_MILLIS)
            // A walk nobody stopped is not a timing worth keeping, so it is dropped here.
            if (expired) return finish()
            delay(POLL_MILLIS)
        }
    }

    private fun arrived() {
        val container = Graph.current
        val session = container.leaveSession.value
        val place = session?.walk?.place
        val startedAt = session?.walkStartedAtMillis
        if (place != null && startedAt != null) {
            val seconds = ((container.timeProvider.nowMillis() - startedAt) / 1_000).toInt()
            // The service is about to stop, so the write rides on the app's scope.
            if (isUsableWalk(seconds)) {
                container.applicationScope.launch {
                    container.placesRepository.recordWalk(place.id, session.stopId, seconds)
                }
            }
        }
        finish()
    }

    private fun finish() {
        Graph.current.leaveSession.value = null
        pollJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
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
        } else {
            builder.addAction(0, "START WALK", serviceIntent(ACTION_WALK))
        }
        builder.addAction(0, "CANCEL", serviceIntent(ACTION_CANCEL))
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
