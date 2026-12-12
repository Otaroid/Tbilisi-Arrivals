package otaroid.arrivals.widget

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.repository.AssistantRepository
import otaroid.arrivals.widget.domain.repository.GeocodedPlace
import otaroid.arrivals.widget.domain.repository.GeocoderRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.TripPlannerRepository
import otaroid.arrivals.widget.domain.usecase.AskTripUseCase
import otaroid.arrivals.widget.domain.usecase.AskedTrip

class AskGeocodeTest {
    private val theatre = Coordinates(41.7009, 44.7967)
    private var geocoded: Result<GeocodedPlace?> = Result.success(null)
    private var geocoderCalls = 0
    private var plannedTo: Coordinates? = null
    private var reply = "Rustaveli Theatre\nTIME: NOW\nMODE: DEPART"

    private val useCase = AskTripUseCase(
        assistant = object : AssistantRepository {
            override suspend fun isSupported() = true
            override suspend fun ask(prompt: String, maxOutputTokens: Int) = reply
        },
        placesRepository = RoutedWalksTest.FakePlaces(emptyList()),
        stopsRepository = object : StopsRepository {
            override fun prewarm() = Unit
            override suspend fun stops(forceRefresh: Boolean) =
                Result.success(listOf(Stop("1", "1", "Vake Park", Coordinates(41.71, 44.75))))
            override suspend fun nearby(origin: Coordinates, limit: Int) = Result.success(emptyList<NearbyStop>())
        },
        geocoder = object : GeocoderRepository {
            override suspend fun search(query: String): Result<GeocodedPlace?> {
                geocoderCalls++
                return geocoded
            }
        },
        locationRepository = object : LocationRepository {
            override suspend fun currentCoordinates() = RoutedWalksTest.Origin
        },
        planner = object : TripPlannerRepository {
            override suspend fun plan(from: Coordinates, to: Coordinates, atMillis: Long, arriveBy: Boolean): Result<List<Itinerary>> {
                plannedTo = to
                return Result.success(emptyList())
            }
        },
        timeProvider = { 1_000_000L },
    )

    @Test fun `nominatim hit plans to it`() = runTest {
        geocoded = Result.success(GeocodedPlace("Rustaveli Theatre", theatre))

        val result = useCase("rustaveli theatre")

        assertEquals("Rustaveli Theatre", (result as AskedTrip.Planned).destination)
        assertEquals(theatre, plannedTo)
    }

    @Test fun `nominatim miss is unknown place`() = runTest {
        assertEquals(AskedTrip.UnknownPlace("Rustaveli Theatre"), useCase("rustaveli theatre"))
    }

    @Test fun `nominatim failure is offline`() = runTest {
        geocoded = Result.failure(IllegalStateException("offline"))

        assertEquals(AskedTrip.Offline, useCase("rustaveli theatre"))
    }

    @Test fun `stop match never calls nominatim`() = runTest {
        reply = "Vake Park\nTIME: NOW\nMODE: DEPART"

        useCase("vake park")

        assertEquals(0, geocoderCalls)
    }
}
