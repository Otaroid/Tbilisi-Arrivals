package otaroid.arrivals.widget.domain.model

/**
 * The map's visible rectangle, as the map itself reports it after a pan or a zoom.
 *
 * Tbilisi sits nowhere near the antimeridian, so a box whose [west] is greater than its
 * [east] is not a case this has to handle — a wrapped box would read as empty rather than
 * as the whole world.
 */
data class MapBounds(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
) {
    /** What the rider is looking at, which is what "closest" is measured from. */
    val center: Coordinates
        get() = Coordinates(latitude = (south + north) / 2, longitude = (west + east) / 2)

    operator fun contains(coordinates: Coordinates): Boolean =
        coordinates.latitude in south..north && coordinates.longitude in west..east
}

/**
 * The stops one screenful of map draws, plus the count it had to leave off. The count is
 * carried rather than dropped so the map can say so — a board silently showing two thirds
 * of the stops would read as the network being thinner than it is.
 */
data class VisibleStops(
    val stops: List<Stop>,
    val hiddenCount: Int,
)
