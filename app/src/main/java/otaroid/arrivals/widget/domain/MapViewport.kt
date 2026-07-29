package otaroid.arrivals.widget.domain

import kotlin.math.cos
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.MapBounds
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.VisibleStops

/**
 * The stops inside [bounds], nearest the middle of the view first and no more than [limit]
 * of them.
 *
 * The whole network is a few thousand stops, and a pin is a view the map has to lay out and
 * hit-test, so a city-wide zoom would spend its frame budget drawing a solid mass of dots.
 * The cap is a frame-rate ceiling, and ordering by distance from [MapBounds.center] decides
 * what it keeps: the stops nearest where the rider is actually looking, so zooming out
 * thins the edges of the view rather than the middle.
 *
 * This runs on the main thread every time the map settles, which is what its shape is about:
 * the ranking key is computed once per stop rather than once per comparison, and it is
 * [rankFrom] rather than [distanceTo] — see there for why a great-circle distance is the wrong
 * tool for putting a screenful in order.
 */
fun List<Stop>.inside(bounds: MapBounds, limit: Int): VisibleStops {
    val visible = filter { it.coordinates in bounds }
    if (visible.size <= limit) return VisibleStops(stops = visible, hiddenCount = 0)
    val rank = bounds.center.rankFrom()
    return VisibleStops(
        stops = visible
            // Paired first so the key is measured once per stop. `sortedBy` evaluates its
            // selector on every comparison, which over a few thousand stops is tens of
            // thousands of measurements for the few hundred that get drawn.
            .map { it to rank(it.coordinates) }
            .sortedBy { (_, rank) -> rank }
            .map { (stop, _) -> stop }
            .take(limit),
        hiddenCount = visible.size - limit,
    )
}

/**
 * How far a point is from this one, for the sole purpose of putting points in order.
 *
 * Not meters, and not a great circle: flat, squared, and scaled so a degree of longitude counts
 * for what it is worth at this latitude. Over one screenful of map that ordering is the same one
 * [distanceTo] gives, and it costs two multiplications where the great-circle formula costs four
 * trigonometric calls and two square roots — the one cosine here is taken once for the whole
 * screenful rather than once per stop.
 *
 * Never show the result to anyone. It is a sort key, not a distance; a stop's distance on the
 * board comes from [distanceTo].
 */
private fun Coordinates.rankFrom(): (Coordinates) -> Double {
    val lonScale = cos(Math.toRadians(latitude))
    return { other ->
        val deltaLat = other.latitude - latitude
        val deltaLon = (other.longitude - longitude) * lonScale
        deltaLat * deltaLat + deltaLon * deltaLon
    }
}
