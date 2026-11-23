package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary

interface TripPlannerRepository {
    /**
     * The TTC planner's itineraries from [from] to [to], leaving no earlier than [atMillis] — or,
     * when [arriveBy], getting there no later than it.
     */
    suspend fun plan(
        from: Coordinates,
        to: Coordinates,
        atMillis: Long,
        arriveBy: Boolean = false,
    ): Result<List<Itinerary>>
}
