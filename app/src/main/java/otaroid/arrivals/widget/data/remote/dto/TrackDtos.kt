package otaroid.arrivals.widget.data.remote.dto

import kotlinx.serialization.Serializable

/** One route calling at a stop (`v2/stops/{id}/routes`). [mode] tells a bus from a metro line of the same name. */
@Serializable
data class StopRouteDto(val id: String, val shortName: String = "", val mode: String = "")

/** `v3/routes/{id}`: the route and its directions. */
@Serializable
data class RouteDetailDto(val id: String, val shortName: String = "", val patterns: List<PatternDto> = emptyList())

@Serializable
data class PatternDto(val patternSuffix: String)

/** A Google encoded polyline at five decimals. */
@Serializable
data class PolylineDto(val encodedValue: String = "")

/** A live bus (`v3/routes/{id}/positions`), keyed by pattern suffix in the reply. */
@Serializable
data class PositionDto(val vehicleId: String, val lat: Double, val lon: Double, val nextStopId: String = "")
