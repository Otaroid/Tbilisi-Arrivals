package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.Place

interface PlacesRepository {
    val places: Flow<List<Place>>

    /** Timed walks in seconds, oldest first, keyed by [otaroid.arrivals.widget.domain.walkKey]. */
    val walkTimings: Flow<Map<String, List<Int>>>

    suspend fun add(place: Place)

    /** Drops the place and every walk timed from it. */
    suspend fun remove(placeId: String)

    suspend fun recordWalk(placeId: String, stopId: String, seconds: Int)
}
