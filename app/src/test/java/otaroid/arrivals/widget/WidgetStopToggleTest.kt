package otaroid.arrivals.widget

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.StopBoard
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.domain.model.selectedIndex
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.usecase.ResolveWalkUseCase
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.WidgetSelectionRepository
import otaroid.arrivals.widget.domain.repository.WidgetSnapshotRepository
import otaroid.arrivals.widget.domain.usecase.AdvanceWidgetStopUseCase
import otaroid.arrivals.widget.domain.usecase.BuildWidgetSnapshotUseCase
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.widget.WidgetUpdater

private const val BUILD_TIME = 1_700_000_000_000L

/** Liberty Square, and stops laid out at rising distances from it. */
private val Origin = Coordinates.TBILISI_CENTER

/** What the widget toggles between, and how the snapshot behind it is picked. */
class WidgetStopToggleTest {

    private val favoritesRepository = FakeFavoritesRepository()
    private val stopsRepository = FakeStopsRepository()
    private val locationRepository = FakeLocationRepository()
    private val snapshotRepository = FakeSnapshotRepository()
    private val selectionRepository = FakeSelectionRepository()
    private val widgetUpdater = RecordingWidgetUpdater()

    @Test
    fun `the snapshot carries the three nearest favorites, nearest first`() = runTest {
        favoritesRepository.favorites.value = stopsRepository.all.reversed().map(::favorite)

        val boards = buildSnapshot().boards

        assertEquals(listOf("near", "middle", "far"), boards.map { it.stopId })
        assertTrue(boards.all { it.distanceMeters != null })
    }

    @Test
    fun `a favorite out of reach is left off, so the nearest one stands alone`() = runTest {
        favoritesRepository.favorites.value =
            listOf(favorite(stopsRepository.all.last()), favorite(stopsRepository.all.first()))

        val boards = buildSnapshot().boards

        assertEquals(listOf("near"), boards.map { it.stopId })
    }

    @Test
    fun `everything out of reach still leaves the nearest on the board`() = runTest {
        favoritesRepository.favorites.value =
            stopsRepository.all.filter { it.id in setOf("beyond", "furthest") }.map(::favorite)

        val boards = buildSnapshot().boards

        assertEquals(listOf("furthest"), boards.map { it.stopId })
    }

    @Test
    fun `without a fix every favorite goes on the board and none carries a distance`() = runTest {
        favoritesRepository.favorites.value = stopsRepository.all.map(::favorite)
        locationRepository.coordinates = null

        val boards = buildSnapshot().boards

        assertEquals(stopsRepository.all.map { it.id }, boards.map { it.stopId })
        assertTrue(boards.all { it.distanceMeters == null })
    }

    @Test
    fun `one favorite is not worth a fix`() = runTest {
        favoritesRepository.favorites.value = listOf(favorite(stopsRepository.all.first()))

        assertEquals(1, buildSnapshot().boards.size)
        assertFalse(locationRepository.wasAsked)
    }

    @Test
    fun `the toggle steps through every board and wraps back to the first`() = runTest {
        publish("near", "middle", "far")

        advance()
        assertEquals("middle", selectionRepository.selectedStopId.value)
        advance()
        assertEquals("far", selectionRepository.selectedStopId.value)
        advance()
        assertEquals("near", selectionRepository.selectedStopId.value)
    }

    @Test
    fun `a toggle redraws the widget`() = runTest {
        publish("near", "middle")

        advance()

        assertEquals(1, widgetUpdater.updates)
    }

    @Test
    fun `a pick that has left the board reads as the first board`() = runTest {
        val boards = boards("near", "middle", "far")

        assertEquals(0, boards.selectedIndex("unstarred"))
        assertEquals(0, boards.selectedIndex(null))
        assertEquals(2, boards.selectedIndex("far"))
    }

    @Test
    fun `toggling from a pick that has left the board moves on from the first`() = runTest {
        publish("near", "middle", "far")
        selectionRepository.selectedStopId.value = "unstarred"

        advance()

        assertEquals("middle", selectionRepository.selectedStopId.value)
    }

    @Test
    fun `a single board has nothing to toggle to`() = runTest {
        publish("near")

        advance()

        assertNull(selectionRepository.selectedStopId.value)
        assertEquals(0, widgetUpdater.updates)
    }

    @Test
    fun `nothing published yet leaves the selection alone`() = runTest {
        advance()

        assertNull(selectionRepository.selectedStopId.value)
        assertEquals(0, widgetUpdater.updates)
    }

    private suspend fun buildSnapshot() = BuildWidgetSnapshotUseCase(
        favoritesRepository = favoritesRepository,
        stopsRepository = stopsRepository,
        locationRepository = locationRepository,
        loadArrivals = LoadArrivalsUseCase(FakeArrivalsRepository()),
        placesRepository = NoPlaces,
        resolveWalk = ResolveWalkUseCase(NoPlaces, stopsRepository),
        accuracy = FakeAccuracy(),
        timeProvider = TimeProvider { BUILD_TIME },
    )()

    private suspend fun advance() = AdvanceWidgetStopUseCase(
        snapshotRepository = snapshotRepository,
        selectionRepository = selectionRepository,
        widgetUpdater = widgetUpdater,
    )()

    private fun publish(vararg stopIds: String) {
        snapshotRepository.snapshot.value =
            WidgetSnapshot(updatedAt = BUILD_TIME, boards = boards(*stopIds))
    }

    private fun boards(vararg stopIds: String) = stopIds.map { stopId ->
        StopBoard(
            stopId = stopId,
            code = stopId,
            name = stopId.uppercase(),
            arrivals = ArrivalsState.Ready(emptyList()),
        )
    }

    private fun favorite(stop: Stop) = FavoriteStop(stop.id, stop.code, stop.name)

    /** No saved places: these tests are about which boards, not when to leave. */
    private object NoPlaces : PlacesRepository {
        override val places = MutableStateFlow<List<Place>>(emptyList())
        override val walkTimings = MutableStateFlow<Map<String, List<Int>>>(emptyMap())
        override suspend fun add(place: Place) = Unit
        override suspend fun remove(placeId: String) = Unit
        override suspend fun recordWalk(placeId: String, stopId: String, seconds: Int) = Unit
        override val routedWalks = MutableStateFlow<Map<String, otaroid.arrivals.widget.domain.repository.RoutedWalk>>(emptyMap())
        override suspend fun saveRoutedWalk(
            placeId: String,
            stopId: String,
            walk: otaroid.arrivals.widget.domain.repository.RoutedWalk,
        ) = Unit
        override val trips = MutableStateFlow<List<otaroid.arrivals.widget.domain.model.Trip>>(emptyList())
        override val departure = MutableStateFlow<otaroid.arrivals.widget.domain.repository.Departure?>(null)
        override val watchedStopIds = MutableStateFlow<Set<String>>(emptySet())
        override suspend fun addTrip(trip: otaroid.arrivals.widget.domain.model.Trip) = Unit
        override suspend fun removeTrip(tripId: String) = Unit
        override suspend fun setDeparture(departure: otaroid.arrivals.widget.domain.repository.Departure) = Unit
        override suspend fun watchStop(stopId: String) = Unit
    }

    private class FakeFavoritesRepository : FavoritesRepository {
        override val favorites = MutableStateFlow<List<FavoriteStop>>(emptyList())

        override suspend fun toggle(stop: FavoriteStop) = Unit

        override suspend fun rename(stopId: String, customName: String?) = Unit
    }

    /** Five stops: three within reach, so the nearest three are a genuine narrowing. */
    private class FakeStopsRepository : StopsRepository {
        val all = listOf(
            stop("near", metersEast = 100.0),
            stop("middle", metersEast = 500.0),
            stop("far", metersEast = 900.0),
            stop("furthest", metersEast = 4_000.0),
            stop("beyond", metersEast = 9_000.0),
        )

        override fun prewarm() = Unit

        override suspend fun stops(forceRefresh: Boolean): Result<List<Stop>> = Result.success(all)

        override suspend fun nearby(
            origin: Coordinates,
            limit: Int,
        ): Result<List<NearbyStop>> = Result.success(all.map { NearbyStop(it, 0.0) })

        private companion object {
            /** Rough meters-per-degree of longitude at Tbilisi's latitude — order is what matters. */
            const val METERS_PER_DEGREE = 83_000.0

            fun stop(id: String, metersEast: Double) = Stop(
                id = id,
                code = id,
                name = id.uppercase(),
                coordinates = Origin.copy(
                    longitude = Origin.longitude + metersEast / METERS_PER_DEGREE,
                ),
            )
        }
    }

    private class FakeLocationRepository : LocationRepository {
        var coordinates: Coordinates? = Origin
        var wasAsked = false

        override suspend fun currentCoordinates(): Coordinates? {
            wasAsked = true
            return coordinates
        }
    }

    private class FakeArrivalsRepository : ArrivalsRepository {
        override suspend fun arrivals(
            stopId: String,
            forceRefresh: Boolean,
        ): Result<List<Arrival>> = Result.success(emptyList())
    }

    private class FakeSnapshotRepository : WidgetSnapshotRepository {
        override val snapshot = MutableStateFlow<WidgetSnapshot?>(null)

        override suspend fun save(snapshot: WidgetSnapshot) {
            this.snapshot.value = snapshot
        }
    }

    private class FakeSelectionRepository : WidgetSelectionRepository {
        override val selectedStopId = MutableStateFlow<String?>(null)

        override suspend fun select(stopId: String) {
            selectedStopId.value = stopId
        }
    }

    private class RecordingWidgetUpdater : WidgetUpdater {
        var updates = 0

        override suspend fun updateAll() {
            updates++
        }
    }
}
