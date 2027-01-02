package otaroid.arrivals.widget.domain

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.RoutePattern
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition

/** The next buses worth showing — the board's "current and two next". */
const val MAX_TRACKED_BUSES = 3

private const val POLYLINE_PRECISION = 1e5

/** Google's encoded polyline format at five decimals, which is what the TTC gateway sends. */
fun decodePolyline(encoded: String): List<Coordinates> {
    val points = ArrayList<Coordinates>()
    var index = 0
    var lat = 0
    var lon = 0
    while (index < encoded.length) {
        val values = IntArray(2)
        for (field in 0..1) {
            var result = 0
            var shift = 0
            var chunk: Int
            do {
                chunk = encoded[index++].code - 63
                result = result or ((chunk and 0x1f) shl shift)
                shift += 5
            } while (chunk >= 0x20)
            values[field] = if (result and 1 != 0) (result shr 1).inv() else result shr 1
        }
        lat += values[0]
        lon += values[1]
        points += Coordinates(lat / POLYLINE_PRECISION, lon / POLYLINE_PRECISION)
    }
    return points
}

/**
 * The buses still heading for [stopId], nearest first, at most [limit].
 *
 * A bus counts when the pattern it is on calls at [stopId] at or after its next stop — the first
 * such call, so a circular pattern serving the stop twice counts to the one it reaches next. A bus
 * whose next stop is past the rider's has gone by, and one heading for a stop the pattern does not
 * list cannot be placed, so both are dropped rather than guessed at.
 */
fun approachingBuses(
    route: TrackedRoute,
    positions: List<VehiclePosition>,
    stopId: String,
    limit: Int = MAX_TRACKED_BUSES,
): List<ApproachingBus> {
    val patterns = route.patterns.associateBy { it.suffix }
    val measured = HashMap<String, PathMeasure>()
    return positions.mapNotNull { position ->
        val pattern = patterns[position.patternSuffix] ?: return@mapNotNull null
        val next = pattern.stops.indexOfFirst { it.id == position.nextStopId }
        if (next < 0) return@mapNotNull null
        val target = (next until pattern.stops.size).firstOrNull { pattern.stops[it].id == stopId }
            ?: return@mapNotNull null
        val measure = measured.getOrPut(pattern.suffix) { PathMeasure(pattern) }
        // The bus is between its last stop and its next one by definition, so it is only looked
        // for there: on a route that doubles back along the same street, GPS drift would
        // otherwise put it on the later pass, past the rider's stop.
        val busOffset = measure.along(
            position.coordinates,
            from = if (next == 0) 0.0 else measure.stopOffsets[next - 1],
            to = measure.stopOffsets[next],
        )
        ApproachingBus(
            vehicleId = position.vehicleId,
            coordinates = position.coordinates,
            stopsAway = target - next + 1,
            metersAway = max(0.0, measure.stopOffsets[target] - busOffset).roundToInt(),
        )
    }.sortedWith(compareBy({ it.metersAway }, { it.stopsAway })).take(limit)
}

/**
 * The vehicles that are on a pattern calling at [stopId] but have no call there left: they have
 * gone by. A vehicle that cannot be placed is in neither this nor [approachingBuses].
 */
fun passedVehicles(route: TrackedRoute, positions: List<VehiclePosition>, stopId: String): Set<String> {
    val patterns = route.patterns.associateBy { it.suffix }
    return positions.filter { position ->
        val stops = patterns[position.patternSuffix]?.stops.orEmpty()
        val next = stops.indexOfFirst { it.id == position.nextStopId }
        next >= 0 && (next until stops.size).none { stops[it].id == stopId }
    }.mapTo(HashSet()) { it.vehicleId }
}

/**
 * Distances along one pattern's path. Each stop is placed no earlier than the stop before it, so a
 * path that loops back past a stop — a circular route — puts each call on its own pass.
 */
private class PathMeasure(pattern: RoutePattern) {
    private val path = pattern.path.ifEmpty { pattern.stops.map { it.coordinates } }

    /** Metres along the path to each vertex. */
    private val vertexOffsets = DoubleArray(path.size).also { offsets ->
        for (i in 1 until path.size) offsets[i] = offsets[i - 1] + path[i - 1].distanceTo(path[i])
    }

    val stopOffsets: DoubleArray = DoubleArray(pattern.stops.size).also { offsets ->
        var from = 0.0
        pattern.stops.forEachIndexed { i, stop ->
            from = along(stop.coordinates, from)
            offsets[i] = from
        }
    }

    /**
     * Where [point] falls along the path between [from] and [to] metres: the nearest point on
     * that part of the path. Flat geometry, longitude scaled once for the latitude — over a
     * city that is metres of error against a great circle, and it is only ever compared locally.
     */
    fun along(point: Coordinates, from: Double, to: Double = Double.MAX_VALUE): Double {
        if (path.size < 2) return from
        val lonScale = cos(Math.toRadians(point.latitude))
        var best = from
        var bestDistance = Double.MAX_VALUE
        for (i in 0 until path.size - 1) {
            val start = vertexOffsets[i]
            val end = vertexOffsets[i + 1]
            if (end < from || start > to || end <= start) continue
            val ax = path[i].longitude * lonScale
            val ay = path[i].latitude
            val dx = path[i + 1].longitude * lonScale - ax
            val dy = path[i + 1].latitude - ay
            val px = point.longitude * lonScale - ax
            val py = point.latitude - ay
            val t = ((px * dx + py * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
            // Only the stretch of this segment between [from] and [to] is a candidate.
            val tMin = ((from - start) / (end - start)).coerceIn(0.0, 1.0)
            val tMax = ((to - start) / (end - start)).coerceIn(tMin, 1.0)
            val clamped = t.coerceIn(tMin, tMax)
            val ex = px - dx * clamped
            val ey = py - dy * clamped
            val distance = ex * ex + ey * ey
            if (distance < bestDistance) {
                bestDistance = distance
                best = start + (end - start) * clamped
            }
        }
        return best
    }
}
