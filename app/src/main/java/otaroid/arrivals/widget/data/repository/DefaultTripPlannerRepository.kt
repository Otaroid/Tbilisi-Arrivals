package otaroid.arrivals.widget.data.repository

import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.ItineraryDto
import otaroid.arrivals.widget.data.remote.dto.toDomain
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.repository.TripPlannerRepository

class DefaultTripPlannerRepository(private val api: TtcApi) : TripPlannerRepository {
    override suspend fun plan(
        from: Coordinates,
        to: Coordinates,
        atMillis: Long,
        arriveBy: Boolean,
    ): Result<List<Itinerary>> = safeCall {
        api.plan(from, to, atMillis, arriveBy).itineraries.map(ItineraryDto::toDomain)
    }
}
