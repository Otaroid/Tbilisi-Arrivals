package otaroid.arrivals.widget.ui.format

import otaroid.arrivals.widget.domain.model.ApproachingBus

/**
 * One tracked bus as the board reads it: `#3864 · 4 STOPS · 1.2 KM · 6 MIN`. The number is the
 * vehicle's own, without the feed's `1:` prefix; the minutes only when the gateway's could be
 * matched to this bus.
 */
fun busRowLabel(bus: ApproachingBus): String = listOfNotNull(
    "#${bus.vehicleId.substringAfter(':')}",
    if (bus.stopsAway == 1) "1 STOP" else "${bus.stopsAway} STOPS",
    formatDistance(bus.metersAway.toDouble()),
    bus.waitMinutes?.let { "$it MIN" },
).joinToString(" · ")
