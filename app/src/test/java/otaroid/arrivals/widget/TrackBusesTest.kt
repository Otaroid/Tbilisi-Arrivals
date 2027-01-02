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
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.RoutePattern
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.BusTrackerRepository
import otaroid.arrivals.widget.domain.usecase.BusObserver
import otaroid.arrivals.widget.domain.usecase.TrackBusesUseCase
import otaroid.arrivals.widget.domain.usecase.TrackResult
import otaroid.arrivals.widget.domain.usecase.withPositions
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
    private val accuracy = FakeAccuracy()
    private var now = 0L
    private val trackBuses = TrackBusesUseCase(tracker, arrivals, BusObserver(accuracy), { now })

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
        val viewModel = TrackViewModel("s4", "S4", "301", trackBuses, accuracy)
        viewModel.onAction(TrackAction.Refresh)
        advanceUntilIdle()

        tracker.positions = Result.failure(IllegalStateException("offline"))
        viewModel.onAction(TrackAction.Refresh)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.result.toString(), state.result is TrackResult.Buses)
        assertTrue(state.isStale)
    }

    @Test fun `a bus followed to the stop is filed with how late it was`() = runTest {
        arrivals.waits = listOf(3)
        for ((minute, next) in listOf("s1", "s2", "s3", "s4").withIndex()) {
            now = minute * 60_000L
            tracker.positions = Result.success(listOf(bus("a", next)))
            trackBuses("s4", "301")
        }
        now = 4 * 60_000L
        arrivals.waits = emptyList()
        tracker.positions = Result.success(emptyList())
        trackBuses("s4", "301")

        val record = accuracy.records.value.single()
        // Seen at 0, 1, 2 and 3 min saying "3 MIN"; came at 3.5: out by +0.5, -0.5, -1.5, -2.5.
        assertEquals(listOf(4, 3, -60), listOf(record.readings, record.onTime, record.lateSeconds))
        assertEquals("S4", record.stopName)
    }

    @Test fun `an empty feed while buses are due is an outage, not ghosts`() = runTest {
        arrivals.waits = listOf(9)
        tracker.positions = Result.success(listOf(bus("a", next = "s1")))
        trackBuses("s4", "301")
        tracker.positions = Result.success(emptyList())
        repeat(10) {
            now += 30_000L
            trackBuses("s4", "301")
        }
        assertTrue(accuracy.records.value.isEmpty())
    }

    @Test fun `position times reach the board by order`() {
        val board = listOf(
            Arrival("301", "CENTER", true, 3), Arrival("12", "X", true, 4), Arrival("301", "CENTER", true, 9),
        )
        val near = ApproachingBus("a", at(0.0), 4, 2_000, waitMinutes = 3, positionMinutes = 10)
        val far = ApproachingBus("b", at(0.0), 9, 4_000, waitMinutes = null, positionMinutes = 16)
        assertEquals(listOf(10, null, null), board.withPositions("301", listOf(near, far)).map { it.positionMinutes })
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
