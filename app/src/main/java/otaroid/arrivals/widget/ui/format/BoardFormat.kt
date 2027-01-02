package otaroid.arrivals.widget.ui.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.model.Arrival

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** Board-style distance: whole meters up close, one decimal kilometer beyond that. */
fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.roundToInt()} M" else "%.1f KM".format(meters / 1000)

fun formatClock(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT)

/**
 * How long since [sinceMillis], as `MM:SS` — or `H:MM:SS` once it passes the hour.
 *
 * That is `DateUtils.formatElapsedTime`, which is what the widget's `Chronometer` prints with
 * no format of its own. The app mirrors it here rather than picking its own shape, so the two
 * boards cannot read differently at the same moment. A clock that moved backwards — a manual
 * time change, a network sync — reads `00:00` rather than counting down.
 */
fun formatElapsed(sinceMillis: Long, nowMillis: Long): String {
    val total = ((nowMillis - sinceMillis) / MILLIS_PER_SECOND).coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

/** The widget's time cell: the clock time the bus is due, counted from [fetchedAtMillis]; `--` when unknown. */
fun Arrival.dueClockLabel(fetchedAtMillis: Long): String =
    waitMinutes?.let { formatClock(fetchedAtMillis + it * 60_000L) } ?: "--"

/**
 * A wait a leave time is built on: `8 MIN`, `8 MIN SCHED`, or — when the bus's position says
 * otherwise than the gateway — `~10 MIN (TTC 3)`, so the rider sees both.
 */
fun Arrival.planLabel(): String = when {
    isDisputed -> "~$planMinutes MIN (TTC $waitMinutes)"
    isRealtime -> "$waitMinutes MIN"
    else -> "$waitMinutes MIN SCHED"
}

/** The countdown cell: `DUE`, `N MIN`, or `--` when no time is known. */
fun Arrival.waitLabel(): String = when (val minutes = waitMinutes) {
    null -> "--"
    0 -> "DUE"
    else -> "$minutes MIN"
}
