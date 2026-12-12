package otaroid.arrivals.widget

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.StopDto
import otaroid.arrivals.widget.data.repository.DefaultArrivalsRepository

private const val FRESH_FOR_MILLIS = 30_000L
private const val NETWORK_MILLIS = 200L

class ArrivalsCacheTest {

    private var now = 0L
    private val api = RecordingApi()

    @Test
    fun `callers asking for the same stop at once share one request`() = runTest {
        val repository = repository()

        val boards = listOf(
            async { repository.arrivals("1") },
            async { repository.arrivals("1") },
            async { repository.arrivals("1") },
        ).awaitAll()

        assertEquals(1, api.calls("1"))
        assertTrue(boards.all { it.getOrNull()?.size == 1 })
    }

    @Test
    fun `a board loaded moments ago is replayed`() = runTest {
        val repository = repository()

        repository.arrivals("1")
        now += FRESH_FOR_MILLIS - 1
        repository.arrivals("1")

        assertEquals(1, api.calls("1"))
    }

    @Test
    fun `a stale board is fetched again`() = runTest {
        val repository = repository()

        repository.arrivals("1")
        now += FRESH_FOR_MILLIS
        repository.arrivals("1")

        assertEquals(2, api.calls("1"))
    }

    @Test
    fun `a forced refresh ignores a fresh board`() = runTest {
        val repository = repository()

        repository.arrivals("1")
        repository.arrivals("1", forceRefresh = true)

        assertEquals(2, api.calls("1"))
    }

    @Test
    fun `a failed fetch is not remembered`() = runTest {
        api.failing = true
        val repository = repository()

        val failed = repository.arrivals("1")
        api.failing = false
        val retried = repository.arrivals("1")

        assertTrue(failed.isFailure)
        assertTrue(retried.isSuccess)
        assertEquals(2, api.calls("1"))
    }

    @Test
    fun `each stop is fetched on its own`() = runTest {
        val repository = repository()

        listOf(
            async { repository.arrivals("1") },
            async { repository.arrivals("2") },
        ).awaitAll()

        assertEquals(1, api.calls("1"))
        assertEquals(1, api.calls("2"))
    }

    private fun TestScope.repository() = DefaultArrivalsRepository(
        api = api,
        timeProvider = TimeProvider { now },
        freshForMillis = FRESH_FOR_MILLIS,
        scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
    )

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
        private val calls = mutableMapOf<String, Int>()

        fun calls(stopId: String): Int = calls[stopId] ?: 0

        override suspend fun stops(locale: String): List<StopDto> = emptyList()

        override suspend fun arrivals(stopId: String, locale: String): List<ArrivalDto> {
            calls[stopId] = calls(stopId) + 1
            delay(NETWORK_MILLIS)
            if (failing) error("gateway down")
            return listOf(ArrivalDto(shortName = stopId, realtimeArrivalMinutes = 3))
        }
    }
}
