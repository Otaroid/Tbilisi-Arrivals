package otaroid.arrivals.map

import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay

/** Street-level, which is where a single marker can be picked out from its neighbours. */
const val DEFAULT_ZOOM: Double = 16.0

/**
 * Panning fires continuously; the viewport is only reported once the map settles.
 *
 * A report is not free — it is what makes the caller re-pick its markers — so this is long
 * enough that a drag across town costs a handful of them rather than one per frame, and short
 * enough that letting go feels like it settled immediately.
 */
private const val SETTLE_MILLIS = 300L

/**
 * An OpenStreetMap map with a marker per [MapMarker] — a dot, or the caller's own drawable
 * tinted and plated, whichever the marker asked for.
 *
 * Tiles come from osmdroid, which is a `View`, so this is an `AndroidView`: the map is built
 * once, kept across recompositions, and told about the lifecycle by hand — osmdroid needs
 * `onResume` and `onPause` to start and stop its tile threads and `onDetach` to release them.
 *
 * The map decides nothing about what it draws. [markers] is whatever the caller picked for the
 * bounds this reported through [onViewportChanged], and a tap comes back as the marker's own
 * id — so a caller can hold thousands of points and hand over only the screenful worth drawing.
 *
 * Tiles come from [OsmStandard] — OpenStreetMap's own style, drawn as a negative so it sits
 * dark under the caller's [markers].
 *
 * Note for callers: the tiles are shared on terms that ask for OSM's contributors to
 * be credited wherever they are drawn. This composable draws no credit of its own — put one on
 * screen.
 *
 * @param camera where the map opens, and the only position it is ever told to move to; a new
 *   value pans there, so passing one that changes on every frame would fight the rider's hand.
 * @param initialZoom osmdroid zoom level, applied once when the map is built.
 * @param background what shows through where a tile has not arrived, and the colour of the ring
 *   or plate behind every marker.
 * @param invertTiles draw the tiles as a negative. On, because [OsmStandard] is pale paper with
 *   near-black labels; inverted, the labels read near-white on dark. Costs a colour matrix per tile.
 * @param onMapClick a tap that no marker took.
 */
@Composable
fun OpenStreetMap(
    camera: MapPosition,
    markers: List<MapMarker>,
    onViewportChanged: (MapViewportBounds) -> Unit,
    onMarkerClick: (id: String) -> Unit,
    onMapClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialZoom: Double = DEFAULT_ZOOM,
    background: Color = Color.Black,
    invertTiles: Boolean = true,
    polylines: List<MapPolyline> = emptyList(),
    fitBounds: MapViewportBounds? = null,
) {
    val density = LocalDensity.current
    val resources = LocalResources.current
    val styles = markers.mapTo(LinkedHashSet()) { it.style }
    val icons = remember(styles, background, density, resources) {
        markerIcons(styles, ring = background, density = density, resources = resources)
    }

    // The listeners below are installed once with the map, so they read the current lambdas
    // through these rather than holding the ones they were built with.
    val currentViewportChanged by rememberUpdatedState(onViewportChanged)
    val currentMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentMapClick by rememberUpdatedState(onMapClick)

    val mapView = rememberMapView(camera, initialZoom, background, invertTiles)
    val pool = remember(mapView) { MarkerPool(mapView) }
    // The pool outlives the lambda it was built with, so the current one is pushed onto it
    // after each successful composition rather than during one.
    SideEffect { pool.onClick = { id -> currentMarkerClick(id) } }
    // Held rather than rebuilt so the overlay list below is the only thing that changes.
    val tapCatcher = remember(mapView) { tapCatcher { currentMapClick() } }
    val lines = remember(mapView) { PolylinePool(mapView) }
    FitBoundsEffect(mapView, fitBounds, density)

    DisposableEffect(mapView) {
        // A settled pan can land on the box it started from — a fling that comes back, a zoom
        // in and straight out — and re-picking markers for a view already drawn is wasted work.
        var reported: MapViewportBounds? = null
        fun report() {
            val bounds = mapView.boundingBox.toViewportBounds()
            if (bounds == reported) return
            reported = bounds
            currentViewportChanged(bounds)
        }
        // The bounding box only means anything once the map has been measured, hence the
        // first-layout pass as well as the moves after it.
        val onFirstLayout = MapView.OnFirstLayoutListener { _, _, _, _, _ -> report() }
        val onMove = object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                report()
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean {
                report()
                return false
            }
        }
        val settled = DelayedMapListener(onMove, SETTLE_MILLIS)
        mapView.addOnFirstLayoutListener(onFirstLayout)
        mapView.addMapListener(settled)
        onDispose {
            mapView.removeOnFirstLayoutListener(onFirstLayout)
            mapView.removeMapListener(settled)
            pool.clear()
        }
    }

    AndroidView(
        factory = { mapView },
        // osmdroid paints tiles past its own bounds; unclipped, they show under the caller's bars.
        modifier = modifier.clipToBounds(),
        update = { map ->
            // The tap catcher goes first, so it only sees the taps the markers above it did not
            // take: osmdroid offers a tap to the last overlay in the list first.
            val next = ArrayList<Overlay>(markers.size + polylines.size + 1)
            next.add(tapCatcher)
            // Above the tiles, below every marker, so a pin is never hidden under its own road.
            next.addAll(lines.overlays(polylines, density))
            next.addAll(pool.overlays(markers, icons))
            // Straight at the backing list rather than through the `overlays` facade, which is
            // an AbstractList over a copy-on-write one: every `add` through it copies the whole
            // array, so seating a screenful of markers one at a time is quadratic. Here it is
            // two copies however many there are. The tile overlay is not in this list — the
            // overlay manager holds it apart — so clearing cannot take the map out with it.
            map.overlayManager.overlays().apply {
                clear()
                addAll(next)
            }
            map.invalidate()
        },
    )
}

/**
 * The map itself, built once.
 *
 * [camera] is applied here and then only again if it changes, so a repaint on its own cannot
 * yank the map out from under a pan.
 */
@Composable
private fun rememberMapView(
    camera: MapPosition,
    initialZoom: Double,
    background: Color,
    invertTiles: Boolean,
): MapView {
    val context = LocalContext.current
    val mapView = remember(context) {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(OsmStandard)
            setMultiTouchControls(true)
            // Pinch and double-tap are the gestures; overlaid +/- buttons are Android 2 era.
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            if (invertTiles) overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
            setBackgroundColor(background.toArgb())
            controller.setZoom(initialZoom)
            controller.setCenter(camera.toGeoPoint())
        }
    }

    // What the builder above applied, so a later camera can be told apart from that one.
    val openedOn = remember(mapView) { camera }
    LaunchedEffect(mapView, camera) {
        if (camera != openedOn) mapView.controller.animateTo(camera.toGeoPoint())
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }
    return mapView
}

/**
 * Frames [bounds] when it is first given and again only when it changes — like the camera, a
 * repaint must not undo the rider's pan. Before the first layout the map has no size to fit
 * anything into, so the fit waits for it.
 */
@Composable
private fun FitBoundsEffect(mapView: MapView, bounds: MapViewportBounds?, density: Density) {
    LaunchedEffect(mapView, bounds) {
        bounds ?: return@LaunchedEffect
        val box = BoundingBox(bounds.north, bounds.east, bounds.south, bounds.west)
        val border = with(density) { FitBorder.roundToPx() }
        if (mapView.isLaidOut && mapView.width > 0) {
            mapView.zoomToBoundingBox(box, true, border)
        } else {
            mapView.addOnFirstLayoutListener(object : MapView.OnFirstLayoutListener {
                override fun onFirstLayout(v: android.view.View?, left: Int, top: Int, right: Int, bottom: Int) {
                    mapView.removeOnFirstLayoutListener(this)
                    mapView.zoomToBoundingBox(box, false, border)
                }
            })
        }
    }
}

/** Room left around a fitted box, so markers at its edge are not cut in half. */
private val FitBorder = 48.dp

/**
 * osmdroid lines held by the caller's id and re-pointed only when their points change — the
 * same reasoning as [MarkerPool], at a much smaller scale. A line takes no taps: they fall
 * through to the markers and the map.
 */
private class PolylinePool(private val map: MapView) {
    private val held = HashMap<String, Pair<MapPolyline, Polyline>>()

    fun overlays(lines: List<MapPolyline>, density: Density): List<Overlay> {
        val wanted = lines.associateBy { it.id }
        held.keys.retainAll(wanted.keys)
        return lines.map { line ->
            val current = held[line.id]
            if (current != null && current.first == line) return@map current.second
            val overlay = current?.second ?: Polyline(map).apply {
                infoWindow = null
                setOnClickListener { _, _, _ -> false }
            }
            overlay.setPoints(line.points.map { it.toGeoPoint() })
            overlay.outlinePaint.color = line.color.toArgb()
            overlay.outlinePaint.strokeWidth = with(density) { line.width.toPx() }
            overlay.outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            held[line.id] = line to overlay
            overlay
        }
    }
}

/** Takes the taps the markers did not. */
private fun tapCatcher(onTap: () -> Unit): Overlay = object : Overlay() {
    override fun onSingleTapConfirmed(event: MotionEvent?, mapView: MapView?): Boolean {
        onTap()
        return false
    }
}

private fun MapPosition.toGeoPoint() = GeoPoint(latitude, longitude)

private fun BoundingBox.toViewportBounds() = MapViewportBounds(
    south = latSouth,
    west = lonWest,
    north = latNorth,
    east = lonEast,
)
