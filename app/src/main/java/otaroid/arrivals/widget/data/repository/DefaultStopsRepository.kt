package otaroid.arrivals.widget.data.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.local.StopsFileCache
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.StopDto
import otaroid.arrivals.widget.data.remote.dto.toDomain
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.repository.StopsRepository

/**
 * Single source of truth for stops: memory, then disk cache, then network. Writes back
 * through both caches so the widget worker rarely hits the gateway.
 */
class DefaultStopsRepository(
    private val api: TtcApi,
    private val cache: StopsFileCache,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StopsRepository {

    @Volatile
    private var inMemory: List<Stop>? = null

    override suspend fun stops(forceRefresh: Boolean): Result<List<Stop>> =
        withContext(ioDispatcher) {
            cached(forceRefresh)?.let { return@withContext Result.success(it) }
            fetchAndStore()
        }

    /** Sorting the whole stop list is off-main work, hence the dispatch. */
    override suspend fun nearby(origin: Coordinates, limit: Int): Result<List<NearbyStop>> =
        withContext(ioDispatcher) { stops().map { it.closestTo(origin, limit) } }

    private fun cached(forceRefresh: Boolean): List<Stop>? {
        if (forceRefresh) return null
        return inMemory ?: cache.read()?.also { inMemory = it }
    }

    private suspend fun fetchAndStore(): Result<List<Stop>> =
        safeCall { api.stops().map(StopDto::toDomain) }
            .onSuccess { store(it) }

    private fun store(stops: List<Stop>) {
        inMemory = stops
        cache.write(stops)
    }
}

private fun List<Stop>.closestTo(origin: Coordinates, limit: Int): List<NearbyStop> =
    asSequence()
        .map { NearbyStop(stop = it, distanceMeters = origin.distanceTo(it.coordinates)) }
        .sortedBy { it.distanceMeters }
        .take(limit)
        .toList()
