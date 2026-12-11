package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Coordinates

data class GeocodedPlace(val name: String, val coordinates: Coordinates)

/** Free-text place search inside Tbilisi. Success-null means nothing matched; failure, no answer. */
interface GeocoderRepository {
    suspend fun search(query: String): Result<GeocodedPlace?>
}
