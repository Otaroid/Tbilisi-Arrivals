package otaroid.arrivals.widget.ui.track.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import otaroid.arrivals.map.MapMarker
import otaroid.arrivals.map.MapPolyline
import otaroid.arrivals.map.MapPosition
import otaroid.arrivals.map.MapViewportBounds
import otaroid.arrivals.map.OpenStreetMap
import otaroid.arrivals.widget.R
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.ui.map.components.MapPlaceholder
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

private val RouteWidth = 4.dp
private val StopDotDiameter = 8.dp
private val RiderStopDiameter = 32.dp
private val BusDiameter = 36.dp

private const val TRACK_ZOOM = 15.0

/**
 * The tracker's seam to `:map`, as `StopMap` is the map screen's: the route's road dim, its other
 * stops as dim dots, the rider's stop as the lit pin, and each tracked bus lit, larger, and
 * numbered as its row is. The camera frames the stretch from the farthest bus to the stop.
 */
@Composable
fun TrackMap(
    stop: Stop?,
    route: TrackedRoute?,
    buses: List<ApproachingBus>,
    modifier: Modifier = Modifier,
) {
    if (LocalInspectionMode.current) {
        MapPlaceholder(modifier)
        return
    }
    stop ?: return MapPlaceholder(modifier)
    val palette = ArrivalsTheme.palette
    val lines = remember(route, palette) {
        route?.patterns.orEmpty().map { pattern ->
            MapPolyline(pattern.suffix, pattern.path.map { it.toMap() }, palette.dim, RouteWidth)
        }
    }
    val markers = remember(route, stop, buses, palette) {
        val stops = route?.patterns.orEmpty().flatMap { it.stops }
            .filter { it.id != stop.id }
            .distinctBy { it.id }
            .map { MapMarker(it.id, it.coordinates.toMap(), palette.dim, StopDotDiameter) }
        val rider = MapMarker(stop.id, stop.coordinates.toMap(), palette.text, RiderStopDiameter, R.drawable.ic_bus_pin)
        val tracked = buses.mapIndexed { index, bus ->
            MapMarker(
                id = "bus:${bus.vehicleId}",
                position = bus.coordinates.toMap(),
                color = palette.text,
                diameter = BusDiameter,
                iconRes = R.drawable.ic_bus_pin,
                label = "${index + 1}",
            )
        }
        stops + rider + tracked
    }
    // The farthest bus is the last one; with none, the route's start shows which way it comes from.
    val far = buses.lastOrNull()?.coordinates ?: route?.patterns?.firstOrNull()?.stops?.firstOrNull()?.coordinates
    // Refit only when which buses are tracked changes, not each time they move: a poll every
    // 15 s must not yank the camera out of a pinch the rider made.
    val trackedIds = buses.map { it.vehicleId }
    val frame = remember(stop, route?.routeId, trackedIds) { far?.let { frameOf(stop.coordinates, it) } }

    OpenStreetMap(
        camera = stop.coordinates.toMap(),
        markers = markers,
        onViewportChanged = {},
        onMarkerClick = {},
        onMapClick = {},
        modifier = modifier,
        initialZoom = TRACK_ZOOM,
        background = BoardColors.Black,
        polylines = lines,
        fitBounds = frame,
    )
}

private fun frameOf(a: Coordinates, b: Coordinates) = MapViewportBounds(
    south = minOf(a.latitude, b.latitude),
    west = minOf(a.longitude, b.longitude),
    north = maxOf(a.latitude, b.latitude),
    east = maxOf(a.longitude, b.longitude),
)

private fun Coordinates.toMap() = MapPosition(latitude, longitude)
