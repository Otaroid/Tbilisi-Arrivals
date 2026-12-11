package otaroid.arrivals.widget.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import otaroid.arrivals.widget.data.remote.dto.NominatimPlaceDto
import otaroid.arrivals.widget.data.remote.dto.OsrmRouteResponseDto
import otaroid.arrivals.widget.domain.model.Coordinates

private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org/search"

/** FOSSGIS's foot router — the one openstreetmap.org's own walking directions use. */
private const val OSRM_FOOT_URL = "https://routing.openstreetmap.de/routed-foot/route/v1/foot"

/** Tbilisi, as Nominatim's `viewbox`: lon1,lat1,lon2,lat2. */
private const val TBILISI_VIEWBOX = "44.65,41.85,45.05,41.60"

/**
 * openstreetmap.org's free community services. Both have usage policies — Nominatim at most one
 * request a second and never per keystroke; OSRM no bulk routing — so callers make a request
 * only on a rider's explicit ask or once per new (place, stop) pair, one at a time.
 */
interface OsmApi {
    /** Best match for [query] inside Tbilisi, at most one. */
    suspend fun search(query: String): List<NominatimPlaceDto>

    suspend fun walkRoute(from: Coordinates, to: Coordinates): OsrmRouteResponseDto
}

class KtorOsmApi(private val client: HttpClient) : OsmApi {
    override suspend fun search(query: String): List<NominatimPlaceDto> =
        client.get(NOMINATIM_URL) {
            parameter("q", query)
            parameter("format", "jsonv2")
            parameter("limit", 1)
            parameter("viewbox", TBILISI_VIEWBOX)
            parameter("bounded", 1)
            parameter("accept-language", "ka,en")
        }.body()

    // OSRM takes lon,lat — the other way round from everywhere else in the app.
    override suspend fun walkRoute(from: Coordinates, to: Coordinates): OsrmRouteResponseDto =
        client.get("$OSRM_FOOT_URL/${from.longitude},${from.latitude};${to.longitude},${to.latitude}") {
            parameter("overview", "false")
        }.body()
}
