package otaroid.arrivals.map

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * The types the map speaks in.
 *
 * They are the module's own rather than borrowed from whatever app hosts it: nothing in here
 * knows what a bus stop is, and no osmdroid type crosses the boundary either — a caller maps
 * its own model onto these and back at the one seam.
 */

/** A point on the earth. */
@Immutable
data class MapPosition(
    val latitude: Double,
    val longitude: Double,
)

/**
 * What the map can currently see, as it reports after a pan or a zoom. Callers use it to
 * decide which markers are worth handing back.
 *
 * A box that wraps the antimeridian is not modelled: [west] is always less than [east].
 */
@Immutable
data class MapViewportBounds(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
)

/**
 * One marker on the map, drawn where it is rather than pointing at it from above.
 *
 * [id] is the caller's own — it is what comes back on a tap, so the map never has to hold
 * anything else about what the marker stands for. [color], [diameter] and [iconRes] are the
 * caller's too: a marker's meaning is its own business, and the map only draws what it is
 * given.
 */
@Immutable
data class MapMarker(
    val id: String,
    val position: MapPosition,
    val color: Color,
    val diameter: Dp,
    /**
     * A drawable of the caller's, tinted [color] and fitted inside [diameter] on a plate in
     * the map's background colour. Null draws a plain dot — the map has no artwork of its
     * own, and no opinion about what a marker depicts.
     */
    @param:DrawableRes val iconRes: Int? = null,
    /**
     * A short caption drawn inside the marker in [color] — a number tying it to a list beside
     * the map. Part of the marker's look, so each distinct label is a bitmap of its own.
     */
    val label: String? = null,
)

/**
 * A line along the earth — a road a caller wants traced. [id] is the caller's own, so a line
 * whose points change is re-pointed rather than rebuilt.
 */
@Immutable
data class MapPolyline(
    val id: String,
    val points: List<MapPosition>,
    val color: Color,
    val width: Dp,
)
