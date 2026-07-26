package otaroid.arrivals.widget.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import otaroid.arrivals.widget.core.SystemTimeProvider
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.remote.MAX_PARALLEL_REQUESTS
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.toDomain
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.SoonestFirst
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository

/** Boards are minute-grained, so replaying one for this long cannot change what it shows. */
private const val FRESH_FOR_MILLIS = 30_000L

/**
 * Arrivals with a few seconds of memory. Duplicate gateway calls collapse two ways:
 * callers asking for the same stop at the same time join one in-flight request, and a
 * board loaded moments ago is replayed instead of refetched. Both matter because the
 * nearby list, the favorites board, the route picker and the widget worker all ask for
 * overlapping stops — starring one stop alone re-reads every favorite.
 *
 * Fan-out is capped here rather than per call site, so the cap is global across those
 * callers and so waiting happens before the request timeout starts running.
 */
class DefaultArrivalsRepository(
    private val api: TtcApi,
    private val timeProvider: TimeProvider = SystemTimeProvider,
    private val freshForMillis: Long = FRESH_FOR_MILLIS,
    /**
     * Fetches run in their own scope: one caller walking away (a cancelled ViewModel job,
     * a finished worker) must not cancel the request the other callers are awaiting.
     */
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : ArrivalsRepository {

    private val lock = Mutex()
    private val gate = Semaphore(MAX_PARALLEL_REQUESTS)
    private val cached = mutableMapOf<String, CachedArrivals>()
    private val inFlight = mutableMapOf<String, Deferred<Result<List<Arrival>>>>()

    override suspend fun arrivals(stopId: String, forceRefresh: Boolean): Result<List<Arrival>> {
        val request = lock.withLock {
            if (!forceRefresh) {
                cached[stopId]?.takeIf(::isFresh)?.let { return Result.success(it.arrivals) }
            }
            inFlight.getOrPut(stopId) { scope.async { fetch(stopId) } }
        }
        return request.await()
    }

    private suspend fun fetch(stopId: String): Result<List<Arrival>> = try {
        gate.withPermit { safeCall { load(stopId) } }.onSuccess { store(stopId, it) }
    } finally {
        // Failures are never stored, so the next caller retries. The slot has to be freed
        // even if this fetch is cancelled, or later callers would await a dead request.
        withContext(NonCancellable) { lock.withLock { inFlight -= stopId } }
    }

    private suspend fun load(stopId: String): List<Arrival> =
        api.arrivals(stopId).map(ArrivalDto::toDomain).sortedWith(SoonestFirst)

    private suspend fun store(stopId: String, arrivals: List<Arrival>) = lock.withLock {
        cached[stopId] = CachedArrivals(arrivals, loadedAt = timeProvider.nowMillis())
    }

    private fun isFresh(entry: CachedArrivals): Boolean =
        timeProvider.nowMillis() - entry.loadedAt < freshForMillis

    private data class CachedArrivals(val arrivals: List<Arrival>, val loadedAt: Long)
}
