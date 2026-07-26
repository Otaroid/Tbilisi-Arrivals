package otaroid.arrivals.widget.data.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.local.CachedStops
import otaroid.arrivals.widget.data.local.StopsCache
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.StopDto
import otaroid.arrivals.widget.data.remote.dto.toDomain
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.repository.StopsRepository

/**
 * Single source of truth for stops: memory, then disk cache, then network.
 *
 * The list is the slowest thing the nearby board needs, so waiting on it is avoided three
 * ways: a stored copy is served straight away and a stale one replaced in the background
 * ([prewarm] warms it before the UI even asks), every caller that does hit a cold cache
 * joins the same download, and the disk write happens after the callers have their list.
 */
class DefaultStopsRepository(
    private val api: TtcApi,
    private val cache: StopsCache,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /**
     * Downloads run in their own scope: one caller walking away (a cancelled ViewModel job,
     * a finished worker) must not cancel the download the other callers are awaiting.
     */
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : StopsRepository {

    @Volatile
    private var inMemory: CachedStops? = null

    private val lock = Mutex()
    private var inFlight: Deferred<Result<List<Stop>>>? = null

    override fun prewarm() {
        scope.launch { stops() }
    }

    override suspend fun stops(forceRefresh: Boolean): Result<List<Stop>> =
        withContext(ioDispatcher) {
            if (!forceRefresh) {
                cached()?.let { entry ->
                    if (entry.isStale) refreshInBackground()
                    return@withContext Result.success(entry.stops)
                }
            }
            download()
        }

    /** Sorting the whole stop list is off-main work, hence the dispatch. */
    override suspend fun nearby(origin: Coordinates, limit: Int): Result<List<NearbyStop>> =
        withContext(ioDispatcher) { stops().map { it.closestTo(origin, limit) } }

    private fun cached(): CachedStops? = inMemory ?: cache.read()?.also { inMemory = it }

    /** Replaces a stale list without anyone waiting; the download itself is deduplicated. */
    private fun refreshInBackground() {
        scope.launch { download() }
    }

    private suspend fun download(): Result<List<Stop>> {
        val request = lock.withLock {
            inFlight ?: scope.async { fetchAndStore() }.also { inFlight = it }
        }
        return request.await()
    }

    private suspend fun fetchAndStore(): Result<List<Stop>> = try {
        safeCall { api.stops().map(StopDto::toDomain) }.onSuccess(::store)
    } finally {
        // Failures are never stored, so the next caller retries. The slot has to be freed
        // even if this download is cancelled, or later callers would await a dead request.
        withContext(NonCancellable) { lock.withLock { inFlight = null } }
    }

    private fun store(stops: List<Stop>) {
        inMemory = CachedStops(stops = stops, isStale = false)
        // Callers get the list as soon as it is parsed; writing the few hundred kilobytes
        // back to disk happens off their path.
        scope.launch { cache.write(stops) }
    }
}

private fun List<Stop>.closestTo(origin: Coordinates, limit: Int): List<NearbyStop> =
    asSequence()
        .map { NearbyStop(stop = it, distanceMeters = origin.distanceTo(it.coordinates)) }
        .sortedBy { it.distanceMeters }
        .take(limit)
        .toList()
