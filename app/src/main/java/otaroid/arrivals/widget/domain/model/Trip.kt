package otaroid.arrivals.widget.domain.model

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Tbilisi time: the trips and the timetable live here, whatever zone the phone is set to. */
val TBILISI_ZONE: ZoneId = ZoneId.of("Asia/Tbilisi")

/**
 * A commute the rider makes on a schedule — `HOME → WORK, MON–FRI 08:00–08:45`. During the
 * window the app plans it on its own and says when to leave.
 */
data class Trip(
    val id: String,
    val fromPlaceId: String,
    val toPlaceId: String,
    val days: Set<DayOfWeek>,
    /** Minutes after midnight, Tbilisi time. */
    val startMinute: Int,
    val endMinute: Int,
)

/** One occurrence of a trip's window, as epoch millis. */
data class TripWindow(val startMillis: Long, val endMillis: Long)

/**
 * The window in progress at [nowMillis] or the next one to come; null when the trip has no
 * days. A window that ends past midnight is not supported — end before start reads as empty.
 */
fun Trip.windowAtOrAfter(nowMillis: Long): TripWindow? {
    if (days.isEmpty() || endMinute <= startMinute) return null
    val now = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), TBILISI_ZONE)
    for (offset in 0L..7L) {
        val date = now.toLocalDate().plusDays(offset)
        if (date.dayOfWeek !in days) continue
        val end = at(date.atTime(LocalTime.ofSecondOfDay(endMinute * 60L)))
        if (end <= nowMillis) continue
        return TripWindow(at(date.atTime(LocalTime.ofSecondOfDay(startMinute * 60L))), end)
    }
    return null
}

private fun at(time: LocalDateTime): Long = time.atZone(TBILISI_ZONE).toInstant().toEpochMilli()
