package otaroid.arrivals.widget.ui.map.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import otaroid.arrivals.map.MapMarker
import otaroid.arrivals.map.MapPosition
import otaroid.arrivals.map.MapViewportBounds
import otaroid.arrivals.map.OpenStreetMap
import otaroid.arrivals.widget.R
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.MapBounds
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.ui.map.MapPin
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/** Close enough to read street names, which is the zoom a single stop is picked out at. */
private const val BOARD_ZOOM = 16.0

/**
 * Big enough for the bus inside it to be a bus rather than a smudge, and to be hit with a
 * thumb — a stop the rider has not starred yet is one they are still deciding about. Also sized
 * to sit over the bus-stop glyph OSM's standard style bakes into its tiles.
 */
private val PinDiameter = 24.dp

/** The tapped stop, larger — the popup names it, this is which pin it is. */
private val SelectedPinDiameter = 32.dp

/**
 * The seam between the board and the `:map` module: the map knows nothing about stops or
 * favorites, so a pin's meaning is turned into a colour, a size and a glyph here, and a
 * tapped id is turned back into the [Stop] it stands for. The bus artwork is the app's, not
 * the map's — `:map` tints and plates whatever drawable it is handed.
 */
@Composable
fun StopMap(
    camera: Coordinates,
    pins: List<MapPin>,
    selectedStopId: String?,
    onViewportChanged: (MapBounds) -> Unit,
    onSelectStop: (Stop) -> Unit,
    onDismissSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A preview has no tile threads and no network, so a real map would render an empty grid
    // and say nothing about the screen around it.
    if (LocalInspectionMode.current) {
        MapPlaceholder(modifier)
        return
    }

    val palette = ArrivalsTheme.palette
    val markers = remember(pins, selectedStopId, palette) {
        pins.map { pin ->
            MapMarker(
                id = pin.stop.id,
                position = MapPosition(pin.stop.coordinates.latitude, pin.stop.coordinates.longitude),
                // Starred stops are lit the way their cards are; the rest are dim.
                color = if (pin.isFavorite || pin.stop.id == selectedStopId) {
                    palette.text
                } else {
                    palette.dim
                },
                diameter = if (pin.stop.id == selectedStopId) SelectedPinDiameter else PinDiameter,
                iconRes = R.drawable.ic_bus_pin,
            )
        }
    }
    val byId = remember(pins) { pins.associateBy { it.stop.id } }

    OpenStreetMap(
        camera = MapPosition(camera.latitude, camera.longitude),
        markers = markers,
        onViewportChanged = { onViewportChanged(it.toMapBounds()) },
        onMarkerClick = { id -> byId[id]?.let { onSelectStop(it.stop) } },
        onMapClick = onDismissSelection,
        modifier = modifier,
        initialZoom = BOARD_ZOOM,
        background = BoardColors.Black,
    )
}

private fun MapViewportBounds.toMapBounds() =
    MapBounds(south = south, west = west, north = north, east = east)

/** What a `@Preview` shows in place of the map, so the chrome around it can still be read. */
@Composable
internal fun MapPlaceholder(modifier: Modifier) {
    Box(
        modifier = modifier.fillMaxSize().background(BoardColors.Panel),
        contentAlignment = Alignment.Center,
    ) {
        Text("MAP — NO TILES IN PREVIEW", style = ArrivalsTheme.styles.info)
    }
}
