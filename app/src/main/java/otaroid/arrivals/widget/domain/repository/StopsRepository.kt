package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.Stop

interface StopsRepository {
    /** Whole network stop list; served from cache unless [forceRefresh]. */
    suspend fun stops(forceRefresh: Boolean = false): Result<List<Stop>>

    /** [limit] stops closest to [origin], nearest first. */
    suspend fun nearby(origin: Coordinates, limit: Int): Result<List<NearbyStop>>
}
