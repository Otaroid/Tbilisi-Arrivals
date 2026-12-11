package otaroid.arrivals.widget.data.remote.dto

import java.time.OffsetDateTime
import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.Leg

/** `GET /v2/plan` — an OpenTripPlanner-shaped response. Stops come as names and points, no ids. */
@Serializable
data class PlanDto(val itineraries: List<ItineraryDto> = emptyList())

@Serializable
data class ItineraryDto(
    val startTime: String,
    val endTime: String,
    val legs: List<LegDto> = emptyList(),
)

@Serializable
data class LegDto(
    val mode: String = "WALK",
    val from: PlanPointDto,
    val startTime: String,
    val endTime: String,
    val route: PlanRouteDto? = null,
    val realTime: Boolean = false,
)

@Serializable
data class PlanPointDto(val lat: Double = 0.0, val lon: Double = 0.0, val name: String = "")

@Serializable
data class PlanRouteDto(val shortName: String? = null)

fun ItineraryDto.toDomain(): Itinerary = Itinerary(
    startMillis = startTime.epochMillis(),
    endMillis = endTime.epochMillis(),
    legs = legs.map { leg ->
        Leg(
            mode = leg.mode,
            routeName = leg.route?.shortName,
            fromName = leg.from.name,
            from = Coordinates(leg.from.lat, leg.from.lon),
            startMillis = leg.startTime.epochMillis(),
            endMillis = leg.endTime.epochMillis(),
            isRealtime = leg.realTime,
        )
    },
)

/** `2026-11-23T08:09:06.000+00:00` */
private fun String.epochMillis(): Long = OffsetDateTime.parse(this).toInstant().toEpochMilli()
