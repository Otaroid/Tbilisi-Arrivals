package otaroid.arrivals.widget

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.data.local.CachedStops
import otaroid.arrivals.widget.data.local.StopsCache
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.StopDto
import otaroid.arrivals.widget.data.repository.DefaultStopsRepository
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Stop

private const val NETWORK_MILLIS = 200L

@OptIn(ExperimentalCoroutinesApi::class)
class StopsCacheTest {

    private val api = RecordingApi()

    @Test
    fun `a stale list is served without waiting for the gateway`() = runTest {
        val repository = repository(cacheHolding("cached", isStale = true))

        val served = repository.stops()

        assertEquals(listOf("cached"), served.ids())
        assertEquals(0L, currentTime)
    }

    @Test
    fun `a stale list is replaced in the background`() = runTest {
        val cache = cacheHolding("cached", isStale = true)
        val repository = repository(cache)

        repository.stops()
        advanceUntilIdle()

        assertEquals(1, api.stopsCalls)
        assertEquals(listOf("network"), repository.stops().ids())
        assertEquals(listOf("network"), cache.stored?.stops?.map { it.id })
    }

    @Test
    fun `a fresh list is served from the cache alone`() = runTest {
        val repository = repository(cacheHolding("cached", isStale = false))

        repository.stops()
        advanceUntilIdle()

        assertEquals(0, api.stopsCalls)
    }

    @Test
    fun `callers hitting a cold cache share one download`() = runTest {
        val repository = repository(FakeStopsCache())

        val lists = listOf(
            async { repository.stops() },
            async { repository.stops() },
            async { repository.stops() },
        ).awaitAll()

        assertEquals(1, api.stopsCalls)
        assertTrue(lists.all { it.ids() == listOf("network") })
    }

    @Test
    fun `prewarming leaves the list ready for the first caller`() = runTest {
        val repository = repository(FakeStopsCache())

        repository.prewarm()
        advanceUntilIdle()
        val warmedAt = currentTime
        val served = repository.stops()

        assertEquals(listOf("network"), served.ids())
        assertEquals(1, api.stopsCalls)
        assertEquals(warmedAt, currentTime)
    }

    @Test
    fun `a forced refresh replaces a fresh cache`() = runTest {
        val repository = repository(cacheHolding("cached", isStale = false))

        val served = repository.stops(forceRefresh = true)

        assertEquals(listOf("network"), served.ids())
        assertEquals(1, api.stopsCalls)
    }

    @Test
    fun `a failed download is not remembered`() = runTest {
        api.failing = true
        val repository = repository(FakeStopsCache())

        val failed = repository.stops()
        api.failing = false
        val retried = repository.stops()

        assertTrue(failed.isFailure)
        assertEquals(listOf("network"), retried.ids())
        assertEquals(2, api.stopsCalls)
    }

    private fun TestScope.repository(cache: StopsCache) = DefaultStopsRepository(
        api = api,
        cache = cache,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
    )

    private fun cacheHolding(id: String, isStale: Boolean) =
        FakeStopsCache(CachedStops(stops = listOf(stop(id)), isStale = isStale))

    private class FakeStopsCache(var stored: CachedStops? = null) : StopsCache {
        override fun read(): CachedStops? = stored

        override fun write(stops: List<Stop>) {
            stored = CachedStops(stops = stops, isStale = false)
        }
    }

    private class RecordingApi : TtcApi {
        override suspend fun stopRoutes(stopId: String, locale: String): List<otaroid.arrivals.widget.data.remote.dto.StopRouteDto> = error("unused")
        override suspend fun route(routeId: String, locale: String): otaroid.arrivals.widget.data.remote.dto.RouteDetailDto = error("unused")
        override suspend fun patternStops(routeId: String, suffix: String, locale: String): List<otaroid.arrivals.widget.data.remote.dto.StopDto> = error("unused")
        override suspend fun polylines(routeId: String, suffixes: List<String>): Map<String, otaroid.arrivals.widget.data.remote.dto.PolylineDto> = error("unused")
        override suspend fun positions(routeId: String, suffixes: List<String>): Map<String, List<otaroid.arrivals.widget.data.remote.dto.PositionDto>> = error("unused")

        override suspend fun plan(
            from: otaroid.arrivals.widget.domain.model.Coordinates,
            to: otaroid.arrivals.widget.domain.model.Coordinates,
            atMillis: Long,
            arriveBy: Boolean,
        ) = otaroid.arrivals.widget.data.remote.dto.PlanDto()

        var failing = false
        var stopsCalls = 0
            private set

        override suspend fun stops(locale: String): List<StopDto> {
            stopsCalls++
            delay(NETWORK_MILLIS)
            if (failing) error("gateway down")
            return listOf(StopDto(id = "network", name = "NETWORK", lat = 41.7, lon = 44.8))
        }

        override suspend fun arrivals(stopId: String, locale: String): List<ArrivalDto> =
            emptyList()
    }
}

private fun stop(id: String) = Stop(
    id = id,
    code = null,
    name = id.uppercase(),
    coordinates = Coordinates(latitude = 41.7, longitude = 44.8),
)

private fun Result<List<Stop>>.ids(): List<String>? = getOrNull()?.map { it.id }
