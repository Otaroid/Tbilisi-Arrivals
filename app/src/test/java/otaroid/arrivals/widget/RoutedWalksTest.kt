package otaroid.arrivals.widget

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.repository.Departure
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.RoutedWalk
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.WalkRouterRepository
import otaroid.arrivals.widget.domain.estimatedWalkSeconds
import otaroid.arrivals.widget.domain.usecase.RefreshRoutedWalksUseCase
import otaroid.arrivals.widget.domain.usecase.ResolveWalkUseCase
import otaroid.arrivals.widget.domain.usecase.Walk
import otaroid.arrivals.widget.domain.usecase.WalkSource
import otaroid.arrivals.widget.domain.walkKey

class RoutedWalksTest {
    private val home = Place("P", "HOME", Origin)
    private val stopA = stopAt("A", metersEast = 400.0)
    private val stopB = stopAt("B", metersEast = 2_000.0)
    private val stopC = stopAt("C", metersEast = 600.0)

    private val places = FakePlaces(listOf(home))
    private val favorites = FakeFavorites()
    private val stops = FakeStops()
    private val router = FakeRouter()
    private val refresh = RefreshRoutedWalksUseCase(places, favorites, stops, router)

    @Test fun `refresh routes favorites within reach only`() = runTest {
        favorite(stopA, stopB)
        router.seconds = mapOf(stopA.coordinates to 300)

        refresh()

        assertEquals(listOf(stopA.coordinates), router.asked)
        assertEquals(mapOf(walkKey("P", "A") to RoutedWalk(300, stopA.coordinates)), places.routedWalks.value)
    }

    @Test fun `refresh skips pairs already routed`() = runTest {
        favorite(stopA)
        places.routedWalks.value = mapOf(walkKey("P", "A") to RoutedWalk(300, stopA.coordinates))

        refresh()

        assertEquals(emptyList<Coordinates>(), router.asked)
    }

    @Test fun `refresh refetches when stop moved`() = runTest {
        favorite(stopA)
        val oldSpot = stopAt("A", metersEast = 350.0).coordinates
        places.routedWalks.value = mapOf(walkKey("P", "A") to RoutedWalk(250, oldSpot))
        router.seconds = mapOf(stopA.coordinates to 320)

        refresh()

        assertEquals(RoutedWalk(320, stopA.coordinates), places.routedWalks.value[walkKey("P", "A")])
    }

    @Test fun `refresh skips failed pair and stores the rest`() = runTest {
        favorite(stopA, stopC)
        router.seconds = mapOf(stopC.coordinates to 450)

        refresh()

        assertEquals(mapOf(walkKey("P", "C") to RoutedWalk(450, stopC.coordinates)), places.routedWalks.value)
    }

    private val resolveWalk = ResolveWalkUseCase(places, stops)

    @Test fun `timed walk beats routed`() = runTest {
        places.walkTimings.value = mapOf(walkKey("P", "A") to listOf(200, 220, 240))
        places.routedWalks.value = mapOf(walkKey("P", "A") to RoutedWalk(500, stopA.coordinates))

        assertEquals(Walk(220, home, WalkSource.TIMED), resolveWalk(Origin, "A"))
    }

    @Test fun `routed walk beats estimate`() = runTest {
        places.routedWalks.value = mapOf(walkKey("P", "A") to RoutedWalk(500, stopA.coordinates))

        assertEquals(Walk(500, home, WalkSource.ROUTED), resolveWalk(Origin, "A"))
    }

    @Test fun `estimate when neither`() = runTest {
        val expected = Walk(estimatedWalkSeconds(home.coordinates, stopA.coordinates), home, WalkSource.EST)

        assertEquals(expected, resolveWalk(Origin, "A"))
    }

    @Test fun `moved stop reads estimate until rerouted`() = runTest {
        val oldSpot = stopAt("A", metersEast = 100.0).coordinates
        places.routedWalks.value = mapOf(walkKey("P", "A") to RoutedWalk(120, oldSpot))

        assertEquals(WalkSource.EST, resolveWalk(Origin, "A")!!.source)
    }

    @Test fun `refresh survives a failing store`() = runTest {
        favorite(stopA)
        router.seconds = mapOf(stopA.coordinates to 300)
        places.failWrites = true

        refresh()
    }

    @Test fun `away from places is estimate`() = runTest {
        val away = stopAt("X", metersEast = 3_000.0).coordinates
        places.routedWalks.value = mapOf(walkKey("P", "A") to RoutedWalk(500, stopA.coordinates))

        val walk = resolveWalk(away, "A")!!

        assertEquals(WalkSource.EST, walk.source)
        assertEquals(null, walk.place)
    }

    private fun favorite(vararg stop: Stop) {
        favorites.favorites.value = stop.map { FavoriteStop(it.id, it.code, it.name) }
    }

    private inner class FakeStops : StopsRepository {
        override fun prewarm() = Unit
        override suspend fun stops(forceRefresh: Boolean) = Result.success(listOf(stopA, stopB, stopC))
        override suspend fun nearby(origin: Coordinates, limit: Int) = Result.success(emptyList<NearbyStop>())
    }

    private class FakeRouter : WalkRouterRepository {
        var seconds: Map<Coordinates, Int> = emptyMap()
        val asked = mutableListOf<Coordinates>()

        override suspend fun walkSeconds(from: Coordinates, to: Coordinates): Result<Int> {
            asked += to
            return seconds[to]?.let { Result.success(it) } ?: Result.failure(IllegalStateException("no route"))
        }
    }

    private class FakeFavorites : FavoritesRepository {
        override val favorites = MutableStateFlow<List<FavoriteStop>>(emptyList())
        override suspend fun toggle(stop: FavoriteStop) = Unit
        override suspend fun rename(stopId: String, customName: String?) = Unit
    }

    internal class FakePlaces(places: List<Place>) : PlacesRepository {
        override val places = MutableStateFlow(places)
        override val walkTimings = MutableStateFlow<Map<String, List<Int>>>(emptyMap())
        override val routedWalks = MutableStateFlow<Map<String, RoutedWalk>>(emptyMap())
        override val trips = MutableStateFlow<List<Trip>>(emptyList())
        override val departure = MutableStateFlow<Departure?>(null)
        override val watchedStopIds = MutableStateFlow<Set<String>>(emptySet())
        override suspend fun add(place: Place) = Unit
        override suspend fun remove(placeId: String) = Unit
        override suspend fun recordWalk(placeId: String, stopId: String, seconds: Int) = Unit
        var failWrites = false
        override suspend fun saveRoutedWalk(placeId: String, stopId: String, walk: RoutedWalk) {
            if (failWrites) throw java.io.IOException("disk full")
            routedWalks.update { it + (walkKey(placeId, stopId) to walk) }
        }
        override suspend fun addTrip(trip: Trip) = Unit
        override suspend fun removeTrip(tripId: String) = Unit
        override suspend fun setDeparture(departure: Departure?) = Unit
        override suspend fun watchStop(stopId: String) = Unit
    }

    companion object {
        val Origin = Coordinates(41.7151, 44.8271)

        /** Rough meters per degree of longitude at Tbilisi's latitude. */
        private const val METERS_PER_DEGREE = 83_000.0

        fun stopAt(id: String, metersEast: Double) = Stop(
            id = id,
            code = id,
            name = id,
            coordinates = Origin.copy(longitude = Origin.longitude + metersEast / METERS_PER_DEGREE),
        )
    }
}
