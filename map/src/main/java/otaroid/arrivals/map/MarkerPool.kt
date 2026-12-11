package otaroid.arrivals.map

import android.graphics.drawable.Drawable
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * How many markers to keep built for ids that have panned off screen.
 *
 * A pan is mostly the same markers with a few coming and going, so the ones just off the edge
 * are the ones about to be asked for again. Keeping a few screenfuls' worth means a pan back
 * re-seats markers already built instead of building them. Well past the cap the map is being
 * dragged across the city rather than read, and the pool is cut back to what is on screen.
 */
private const val RETAINED = 1024

/**
 * The map's markers, built once per id and kept.
 *
 * A marker's *appearance* changes often — a star lights it, a tap enlarges it — and a pan
 * changes *which* markers there are, several times a second. Rebuilding an
 * [org.osmdroid.views.overlay.Marker] for every id on every one of those was the map's largest
 * repeated cost: hundreds of objects allocated, each one reaching into the map's repository for
 * defaults it was about to have overwritten, all to end up with the icon it had before.
 *
 * So markers are held by id and mutated in place. Position and icon are compared against what
 * was last put on them, so an unchanged marker is touched not at all — the common case during a
 * pan, where the moving thing is the camera and not the stops.
 *
 * Not thread-safe, and not meant to be: it is driven from the composition that owns the map.
 */
internal class MarkerPool(private val map: MapView) {

    /** Read through on every tap, so the pool can outlive the lambda it was built with. */
    var onClick: (id: String) -> Unit = {}

    private val markers = HashMap<String, Marker>()
    private val styles = HashMap<String, MarkerStyle>()
    private val positions = HashMap<String, MapPosition>()

    /**
     * The icon set the markers are currently carrying. A style is only a *request* for an icon —
     * the same style redrawn at a new density or against a new background is a new bitmap under
     * the same key, so a marker whose style has not changed can still be holding the wrong one.
     * Comparing the set by identity catches that, and costs one check per sync.
     */
    private var iconSet: Map<MarkerStyle, Drawable>? = null

    /**
     * The overlays for [specs], in the order given — osmdroid draws overlays in list order, so
     * the caller's order is what decides which of two overlapping markers is on top.
     *
     * A spec whose style has no icon in [icons] is skipped rather than drawn with someone
     * else's: the two maps are built from the same styles, so this only happens mid-change.
     */
    fun overlays(specs: List<MapMarker>, icons: Map<MarkerStyle, Drawable>): List<Marker> {
        val reicon = icons !== iconSet
        iconSet = icons
        val overlays = ArrayList<Marker>(specs.size)
        specs.forEach { spec ->
            val icon = icons[spec.style] ?: return@forEach
            overlays.add(marker(spec, icon, reicon))
        }
        prune(specs)
        return overlays
    }

    private fun marker(spec: MapMarker, icon: Drawable, reicon: Boolean): Marker {
        val marker = markers.getOrPut(spec.id) { newMarker(spec.id) }
        // `put` returns what was there, so each check is the comparison and the record at once.
        if (styles.put(spec.id, spec.style) != spec.style || reicon) marker.icon = icon
        if (positions.put(spec.id, spec.position) != spec.position) {
            marker.position = GeoPoint(spec.position.latitude, spec.position.longitude)
        }
        return marker
    }

    /**
     * A marker anchored on its position rather than a teardrop pointing at it, and with no
     * osmdroid info window: the tap is reported back so the caller can draw whatever it wants
     * in its own theme, instead of osmdroid's white bubble.
     */
    private fun newMarker(id: String) = Marker(map).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        infoWindow = null
        setOnMarkerClickListener { _, _ ->
            onClick(id)
            true
        }
    }

    /** Keeps the pool from growing with every stop the rider has ever panned past. */
    private fun prune(specs: List<MapMarker>) {
        if (markers.size <= RETAINED) return
        val live = specs.mapTo(HashSet(specs.size)) { it.id }
        markers.keys.retainAll(live)
        styles.keys.retainAll(live)
        positions.keys.retainAll(live)
    }

    fun clear() {
        markers.clear()
        styles.clear()
        positions.clear()
        iconSet = null
    }
}
