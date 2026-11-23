package otaroid.arrivals.widget.trips

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import otaroid.arrivals.widget.R
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.model.routeSummary
import otaroid.arrivals.widget.domain.model.windowAtOrAfter
import otaroid.arrivals.widget.domain.usecase.PlannedTrip
import otaroid.arrivals.widget.ui.MainActivity
import otaroid.arrivals.widget.ui.format.formatClock

/** How long before a window opens the first check runs, so a leave time at its very start is caught. */
private const val LEAD_MILLIS = 15 * 60_000L

/** The heads-up comes this long before leave time, then again at it. */
private const val WARN_MILLIS = 5 * 60_000L

/** A check that could not plan tries again this much later, while the window lasts. */
private const val RETRY_MILLIS = 5 * 60_000L

/** A manual check plans the next hour, whatever the schedule says. */
private const val MANUAL_WINDOW_MILLIS = 60 * 60_000L

private const val CHECK_TIMEOUT_MILLIS = 25_000L

private const val ALERT_CHANNEL = "trip_alerts"
private const val INFO_CHANNEL = "trip_info"
private const val ACTION_CHECK = "otaroid.arrivals.widget.trips.CHECK"
private const val EXTRA_TRIP_ID = "tripId"

/**
 * The scheduled side of "when to leave". Nothing runs between windows: one exact alarm per trip
 * sits [LEAD_MILLIS] before its next window. Inside the window each check replans with fresh
 * realtime data and sets the next alarm itself — at five minutes to leave, then at leave time —
 * so the rider is told twice and each time from a plan seconds old.
 */
object TripAlerts {

    /** Re-arms every trip's next window. Safe to call any time; alarms are replaced, not added. */
    suspend fun scheduleAll(context: Context) {
        val container = Graph.current
        val now = container.timeProvider.nowMillis()
        container.placesRepository.trips.first().forEach { trip -> scheduleWindow(context, trip, now) }
    }

    /** Plans [tripId] now and alerts if it is time. [manual] ignores the schedule (settings' CHECK). */
    suspend fun check(context: Context, tripId: String, manual: Boolean) {
        val container = Graph.current
        val trip = container.placesRepository.trips.first().firstOrNull { it.id == tripId } ?: return
        val now = container.timeProvider.nowMillis()
        val window = trip.windowAtOrAfter(now)
        if (!manual && (window == null || now < window.startMillis - LEAD_MILLIS)) {
            return scheduleWindow(context, trip, now)
        }
        val windowStart = if (manual) now else window!!.startMillis
        val windowEnd = if (manual) now + MANUAL_WINDOW_MILLIS else window!!.endMillis
        // A safety net: if this check dies mid-flight (timeout, no network) the chain still goes on.
        // Every outcome below replaces it with the alarm it actually wants.
        if (!manual) setAlarm(context, trip, now + RETRY_MILLIS)

        // Seen leaving already: the rider needs no more telling for this window.
        val departure = container.placesRepository.departure.first()
        if (!manual && departure?.placeId == trip.fromPlaceId && departure.atMillis >= windowStart - LEAD_MILLIS) {
            NotificationManagerCompat.from(context).cancel(trip.notificationId)
            return scheduleWindow(context, trip, windowEnd)
        }

        // The rider leaves inside the window, never before it: an early check plans from its start.
        val planned = container.planTrip(trip, maxOf(now, windowStart)).getOrNull()
        if (planned == null) {
            if (manual) notify(context, trip, "NO TRIP FOUND", "THE PLANNER HAD NOTHING — TRY AGAIN", alert = false)
            return if (now + RETRY_MILLIS < windowEnd) setAlarm(context, trip, now + RETRY_MILLIS)
            else scheduleWindow(context, trip, windowEnd)
        }
        planned.boardingStopId?.let { container.placesRepository.watchStop(it) }

        val leaveAt = planned.plan.leaveAtMillis
        val leaveIn = leaveAt - now
        when {
            !manual && leaveAt > windowEnd -> scheduleWindow(context, trip, windowEnd)
            leaveIn <= 60_000L -> {
                notify(context, trip, "LEAVE NOW · ${planned.summary}", planned.detail(), alert = true)
                scheduleWindow(context, trip, windowEnd)
            }
            leaveIn <= WARN_MILLIS + 30_000L -> {
                notify(context, trip, "LEAVE IN ${(leaveIn + 30_000) / 60_000} MIN · ${planned.summary}", planned.detail(), alert = true)
                setAlarm(context, trip, leaveAt)
            }
            else -> {
                notify(context, trip, "LEAVE ${formatClock(leaveAt)} · ${planned.summary}", planned.detail(), alert = false)
                setAlarm(context, trip, leaveAt - WARN_MILLIS)
            }
        }
    }

    fun canAlarmExactly(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Arms the first check of the next window that has not ended by [afterMillis]. */
    private fun scheduleWindow(context: Context, trip: Trip, afterMillis: Long) {
        val window = trip.windowAtOrAfter(afterMillis + 1) ?: return cancelAlarm(context, trip)
        setAlarm(context, trip, maxOf(window.startMillis - LEAD_MILLIS, Graph.current.timeProvider.nowMillis()))
    }

    private fun setAlarm(context: Context, trip: Trip, atMillis: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = alarmIntent(context, trip.id)
        // Without the exact-alarm grant the check still runs, only Android may shift it by minutes.
        if (canAlarmExactly(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent)
        }
    }

    private fun cancelAlarm(context: Context, trip: Trip) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, trip.id))
    }

    private fun alarmIntent(context: Context, tripId: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        tripId.hashCode(),
        Intent(context, TripAlarmReceiver::class.java).setAction(ACTION_CHECK).putExtra(EXTRA_TRIP_ID, tripId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notify(context: Context, trip: Trip, title: String, text: String, alert: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, if (alert) ALERT_CHANNEL else INFO_CHANNEL)
            .setSmallIcon(R.drawable.ic_bus_pin)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(if (alert) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (alert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        NotificationManagerCompat.from(context).notify(trip.notificationId, notification)
    }

    private fun ensureChannels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(ALERT_CHANNEL, "Time to leave", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(INFO_CHANNEL, "Upcoming trips", NotificationManager.IMPORTANCE_LOW),
            ),
        )
    }

    private val Trip.notificationId: Int get() = id.hashCode()

    private val PlannedTrip.summary: String get() = plan.itinerary.routeSummary

    /** `HOME → WORK · BOARD FREEDOM SQUARE 08:17 · ARRIVE 08:44 · WALK 4 MIN TIMED` */
    private fun PlannedTrip.detail(): String = listOfNotNull(
        "${from.name} → ${to.name}",
        plan.boarding?.let {
            "BOARD ${it.fromName.uppercase()} ${formatClock(it.startMillis)}" + if (it.isRealtime) "" else " SCHED"
        },
        "ARRIVE ${formatClock(plan.itinerary.endMillis)}",
        "WALK ${(plan.walkSeconds + 30) / 60} MIN " + if (walkIsTimed) "TIMED" else "EST",
    ).joinToString(" · ")

    fun checkIntentTripId(intent: Intent): String? =
        intent.takeIf { it.action == ACTION_CHECK }?.getStringExtra(EXTRA_TRIP_ID)
}

/** An alarm went off for a trip: plan it, within the broadcast's own time. */
class TripAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tripId = TripAlerts.checkIntentTripId(intent) ?: return
        Graph.init(context)
        val pending = goAsync()
        Graph.current.applicationScope.launch {
            try {
                withTimeoutOrNull(CHECK_TIMEOUT_MILLIS) { TripAlerts.check(context, tripId, manual = false) }
            } finally {
                pending.finish()
            }
        }
    }
}
