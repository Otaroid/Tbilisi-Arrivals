package otaroid.arrivals.widget.data.remote.dto

import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.Arrival

@Serializable
data class ArrivalDto(
    val shortName: String = "?",
    val headsign: String = "",
    val realtime: Boolean = false,
    val realtimeArrivalMinutes: Int? = null,
    val scheduledArrivalMinutes: Int? = null,
)

fun ArrivalDto.toDomain(): Arrival = Arrival(
    routeName = shortName,
    headsign = headsign,
    isRealtime = realtime,
    waitMinutes = waitMinutes(),
)

/** Realtime wins; a negative scheduled time means the bus already left, so drop it. */
private fun ArrivalDto.waitMinutes(): Int? =
    realtimeArrivalMinutes ?: scheduledArrivalMinutes?.takeIf { it >= 0 }
