package otaroid.arrivals.map

import android.graphics.drawable.Drawable
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * Markers held by id across pans, so a pan only touches the markers that actually changed.
 * Rebuilding a `Marker` per id per pan was the map's largest repeated cost.
 */
internal class MarkerPool(private val mapView: MapView) {

    /** Called with the tapped marker's id. Replaced after each composition. */
    var onClick: (String) -> Unit = {}

    private val pooled = HashMap<String, Pooled>()

    private class Pooled(val marker: Marker, var position: MapPosition, var icon: Drawable?)

    /** The overlays for [markers], in order, reusing and updating pooled ones. */
    fun overlays(markers: List<MapMarker>, icons: Map<MarkerStyle, Drawable>): List<Marker> {
        val wanted = markers.mapTo(HashSet()) { it.id }
        pooled.keys.retainAll(wanted)
        return markers.map { marker ->
            val icon = icons[marker.style]
            val entry = pooled.getOrPut(marker.id) {
                Pooled(build(marker.id), marker.position, null)
                    .also { it.marker.position = marker.position.geo() }
            }
            if (entry.position != marker.position) {
                entry.marker.position = marker.position.geo()
                entry.position = marker.position
            }
            // By identity: the same style can map to a new bitmap (new density or background).
            if (entry.icon !== icon) {
                entry.marker.icon = icon
                entry.icon = icon
            }
            entry.marker
        }
    }

    fun clear() = pooled.clear()

    private fun build(id: String) = Marker(mapView).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        infoWindow = null
        setOnMarkerClickListener { _, _ ->
            onClick(id)
            true
        }
    }

    private fun MapPosition.geo() = GeoPoint(latitude, longitude)
}
