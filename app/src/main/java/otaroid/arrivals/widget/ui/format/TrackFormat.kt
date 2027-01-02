package otaroid.arrivals.widget.ui.format

import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.settledMinutes

/**
 * One tracked bus as the board reads it: `#3864 · 4 STOPS · 1.2 KM · 6 MIN`. The number is the
 * vehicle's own, without the feed's `1:` prefix; the minutes only when the gateway's could be
 * matched to this bus. Where the bus's position tells a different story both show —
 * `~10 MIN (TTC 3)` — and a time known by position alone is `~10 MIN`.
 */
fun busRowLabel(bus: ApproachingBus): String = listOfNotNull(
    "#${bus.vehicleId.substringAfter(':')}",
    if (bus.stopsAway == 1) "1 STOP" else "${bus.stopsAway} STOPS",
    formatDistance(bus.metersAway.toDouble()),
    bus.timeLabel(),
).joinToString(" · ")

private fun ApproachingBus.timeLabel(): String? {
    val settled = settledMinutes(waitMinutes, positionMinutes) ?: return null
    return when (waitMinutes) {
        settled -> "$settled MIN"
        null -> "~$settled MIN"
        else -> "~$settled MIN (TTC $waitMinutes)"
    }
}
