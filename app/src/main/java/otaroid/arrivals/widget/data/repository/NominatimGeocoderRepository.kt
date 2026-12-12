package otaroid.arrivals.widget.data.repository

import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.remote.OsmApi
import otaroid.arrivals.widget.data.remote.dto.coordinates
import otaroid.arrivals.widget.domain.repository.GeocodedPlace
import otaroid.arrivals.widget.domain.repository.GeocoderRepository

/** Nominatim, bounded to Tbilisi. Its name, else the first part of its address, names the hit. */
class NominatimGeocoderRepository(private val api: OsmApi) : GeocoderRepository {
    override suspend fun search(query: String): Result<GeocodedPlace?> = safeCall {
        api.search(query).firstNotNullOfOrNull { hit ->
            hit.coordinates()?.let { coordinates ->
                val name = hit.name.ifBlank { hit.displayName.substringBefore(',') }.ifBlank { query }
                GeocodedPlace(name, coordinates)
            }
        }
    }
}
