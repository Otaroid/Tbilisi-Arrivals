package otaroid.arrivals.widget

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.RoutePattern
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.BusTrackerRepository
import otaroid.arrivals.widget.domain.usecase.TrackBusesUseCase
import otaroid.arrivals.widget.domain.usecase.TrackResult
import otaroid.arrivals.widget.ui.track.TrackAction
import otaroid.arrivals.widget.ui.track.TrackViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class TrackBusesTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    /** Stops 200 m apart due east; the rider waits at s4. */
    private val stops = (0..4).map { Stop("s$it", "$it", "S$it", at(it * 200.0)) }
    private val route = TrackedRoute("1:R301", "301", listOf(RoutePattern("0:01", stops, stops.map { it.coordinates })))

    private val tracker = FakeTracker()
    private val arrivals = FakeArrivals()
    private val trackBuses = TrackBusesUseCase(tracker, arrivals)

    @Test fun `realtime arrivals without positions is no live position`() = runTest {
        arrivals.waits = listOf(5)
        assertEquals(TrackResult.NoLivePosition(route), trackBuses("s4", "301"))
    }

    @Test fun `positions all passed is no bus approaching`() = runTest {
        tracker.positions = Result.success(listOf(bus("v1", next = "x")))
        assertEquals(TrackResult.NoBusApproaching(route), trackBuses("s4", "301"))
    }

    @Test fun `nearest three with paired times`() = runTest {
        tracker.positions = Result.success(listOf(bus("a", next = "s4"), bus("b", next = "s3"), bus("c", next = "s2")))
        arrivals.waits = listOf(12, 2, 7)

        val result = trackBuses("s4", "301") as TrackResult.Buses

        assertEquals(listOf("a" to 2, "b" to 7, "c" to 12), result.buses.map { it.vehicleId to it.waitMinutes })
    }

    @Test fun `times omitted when counts differ`() = runTest {
        tracker.positions = Result.success(listOf(bus("a", next = "s4"), bus("b", next = "s3"), bus("c", next = "s2")))
        arrivals.waits = listOf(2, 7)

        val result = trackBuses("s4", "301") as TrackResult.Buses

        assertEquals(listOf(null, null, null), result.buses.map { it.waitMinutes })
    }

    @Test fun `unknown route name`() = runTest {
        tracker.route = Result.success(null)
        assertEquals(TrackResult.UnknownRoute, trackBuses("s4", "301"))
    }

    @Test fun `failed poll keeps last buses`() = runTest {
        tracker.positions = Result.success(listOf(bus("a", next = "s4")))
        val viewModel = TrackViewModel("s4", "S4", "301", trackBuses)
        viewModel.onAction(TrackAction.Refresh)
        advanceUntilIdle()

        tracker.positions = Result.failure(IllegalStateException("offline"))
        viewModel.onAction(TrackAction.Refresh)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.result.toString(), state.result is TrackResult.Buses)
        assertTrue(state.isStale)
    }

    private inner class FakeTracker : BusTrackerRepository {
        var route: Result<TrackedRoute?> = Result.success(this@TrackBusesTest.route)
        var positions: Result<List<VehiclePosition>> = Result.success(emptyList())
        override suspend fun route(stopId: String, routeName: String) = route
        override suspend fun positions(route: TrackedRoute) = positions
    }

    private class FakeArrivals : ArrivalsRepository {
        var waits: List<Int> = emptyList()
        override suspend fun arrivals(stopId: String, forceRefresh: Boolean): Result<List<Arrival>> =
            Result.success(
                waits.map { Arrival("301", "CENTER", isRealtime = true, waitMinutes = it) } +
                    Arrival("301", "CENTER", isRealtime = false, waitMinutes = 40) +
                    Arrival("12", "ELSEWHERE", isRealtime = true, waitMinutes = 1),
            )
    }

    private fun bus(id: String, next: String): VehiclePosition {
        val index = stops.indexOfFirst { it.id == next }
        return VehiclePosition(id, at(if (index > 0) index * 200.0 - 100.0 else 0.0), next, "0:01")
    }

    private companion object {
        val Origin = Coordinates(41.7151, 44.8271)

        fun at(east: Double) = Coordinates(
            Origin.latitude,
            Origin.longitude + east / (111_195.0 * Math.cos(Math.toRadians(Origin.latitude))),
        )
    }
}
