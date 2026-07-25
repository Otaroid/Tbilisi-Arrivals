package otaroid.arrivals.widget.data.remote.dto

import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Stop

@Serializable
data class StopDto(
    val id: String,
    val code: String? = null,
    val name: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
)

fun StopDto.toDomain(): Stop = Stop(
    id = id,
    code = code,
    name = name,
    coordinates = Coordinates(latitude = lat, longitude = lon),
)
