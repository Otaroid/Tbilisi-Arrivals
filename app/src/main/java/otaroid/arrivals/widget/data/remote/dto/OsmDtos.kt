package otaroid.arrivals.widget.data.remote.dto

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.Coordinates

/** One Nominatim `format=jsonv2` hit. Nominatim sends coordinates as strings. */
@Serializable
data class NominatimPlaceDto(
    val lat: String,
    val lon: String,
    val name: String = "",
    @SerialName("display_name") val displayName: String = "",
)

/** Null when either coordinate does not parse — a reply is untrusted input. */
fun NominatimPlaceDto.coordinates(): Coordinates? {
    val latitude = lat.toDoubleOrNull() ?: return null
    val longitude = lon.toDoubleOrNull() ?: return null
    return Coordinates(latitude, longitude)
}

@Serializable
data class OsrmRouteResponseDto(val code: String, val routes: List<OsrmRouteDto> = emptyList())

/** [duration] is in seconds, for the profile the server was asked on (foot). */
@Serializable
data class OsrmRouteDto(val duration: Double)

/** The first route's walk in whole seconds; null when OSRM found none. */
fun OsrmRouteResponseDto.walkSeconds(): Int? =
    routes.firstOrNull()?.takeIf { code == "Ok" }?.duration?.roundToInt()
