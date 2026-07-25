package otaroid.arrivals.widget.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import otaroid.arrivals.widget.domain.model.Coordinates

private const val EARTH_RADIUS_M = 6_371_000.0

/** Great-circle distance in meters. */
fun Coordinates.distanceTo(other: Coordinates): Double {
    val deltaLat = Math.toRadians(other.latitude - latitude)
    val deltaLon = Math.toRadians(other.longitude - longitude)
    val chord = haversine(deltaLat) +
        cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) * haversine(deltaLon)
    return EARTH_RADIUS_M * 2 * atan2(sqrt(chord), sqrt(1 - chord))
}

private fun haversine(deltaRadians: Double): Double = sin(deltaRadians / 2).let { it * it }
