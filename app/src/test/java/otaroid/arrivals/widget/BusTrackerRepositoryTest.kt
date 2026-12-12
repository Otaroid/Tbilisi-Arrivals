package otaroid.arrivals.widget

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.PatternDto
import otaroid.arrivals.widget.data.remote.dto.PlanDto
import otaroid.arrivals.widget.data.remote.dto.PolylineDto
import otaroid.arrivals.widget.data.remote.dto.PositionDto
import otaroid.arrivals.widget.data.remote.dto.RouteDetailDto
import otaroid.arrivals.widget.data.remote.dto.StopDto
import otaroid.arrivals.widget.data.remote.dto.StopRouteDto
import otaroid.arrivals.widget.data.repository.DefaultBusTrackerRepository
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.VehiclePosition

class BusTrackerRepositoryTest {
    private val api = FakeApi()
    private val repository = DefaultBusTrackerRepository(api)

    @Test fun `route keeps only patterns containing the stop`() = runTest {
        val route = repository.route("1:500", "301").getOrThrow()!!
        assertEquals(listOf("1:01"), route.patterns.map { it.suffix })
        assertEquals(listOf("1:499", "1:500"), route.patterns.single().stops.map { it.id })
    }

    @Test fun `route lookup prefers bus over metro with same short name`() = runTest {
        api.routesAtStop = listOf(StopRouteDto("1:Metro_1", "301", "SUBWAY"), StopRouteDto("1:R301", "301", "BUS"))
        assertEquals("1:R301", repository.route("1:500", "301").getOrThrow()!!.routeId)
    }

    @Test fun `route is cached per stop and name`() = runTest {
        repository.route("1:500", "301")
        repository.route("1:500", "301")
        assertEquals(1, api.routeCalls)
    }

    @Test fun `missing route name is null`() = runTest {
        assertNull(repository.route("1:500", "999").getOrThrow())
    }

    @Test fun `positions are flattened with their pattern`() = runTest {
        val route = repository.route("1:500", "301").getOrThrow()!!
        assertEquals(
            listOf(VehiclePosition("1:3864", Coordinates(41.72, 44.71), "1:499", "1:01")),
            repository.positions(route).getOrThrow(),
        )
    }

    @Test fun `position dto parses gateway json`() {
        val dto = Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, List<PositionDto>>>(
            """{"0:01":[{"vehicleId":"1:3864","lat":41.72,"lon":44.71,"heading":83.0,"nextStopId":"1:981"}],"1:01":[]}""",
        )
        assertEquals(PositionDto("1:3864", 41.72, 44.71, "1:981"), dto.getValue("0:01").single())
    }

    private class FakeApi : TtcApi {
        var routesAtStop = listOf(StopRouteDto("1:R301", "301", "BUS"))
        var routeCalls = 0

        override suspend fun stopRoutes(stopId: String, locale: String) = routesAtStop

        override suspend fun route(routeId: String, locale: String): RouteDetailDto {
            routeCalls++
            return RouteDetailDto(routeId, "301", listOf(PatternDto("0:01"), PatternDto("1:01")))
        }

        override suspend fun patternStops(routeId: String, suffix: String, locale: String) = when (suffix) {
            "1:01" -> listOf(StopDto("1:499", lat = 41.71, lon = 44.70), StopDto("1:500", lat = 41.72, lon = 44.72))
            else -> listOf(StopDto("1:600"), StopDto("1:601"))
        }

        override suspend fun polylines(routeId: String, suffixes: List<String>) =
            suffixes.associateWith { PolylineDto("sc~|F_t`qG") }

        override suspend fun positions(routeId: String, suffixes: List<String>) = mapOf(
            "1:01" to listOf(PositionDto("1:3864", 41.72, 44.71, "1:499")),
            "0:01" to emptyList(),
        )

        override suspend fun stops(locale: String): List<StopDto> = error("unused")
        override suspend fun arrivals(stopId: String, locale: String): List<ArrivalDto> = error("unused")
        override suspend fun plan(from: Coordinates, to: Coordinates, atMillis: Long, arriveBy: Boolean): PlanDto =
            error("unused")
    }
}
