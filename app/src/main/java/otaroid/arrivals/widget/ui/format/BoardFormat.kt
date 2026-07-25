package otaroid.arrivals.widget.ui.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.model.Arrival

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

/** Board-style distance: whole meters up close, one decimal kilometer beyond that. */
fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.roundToInt()} M" else "%.1f KM".format(meters / 1000)

fun formatClock(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT)

/** The countdown cell: `DUE`, `N MIN`, or `--` when no time is known. */
fun Arrival.waitLabel(): String = when (val minutes = waitMinutes) {
    null -> "--"
    0 -> "DUE"
    else -> "$minutes MIN"
}
