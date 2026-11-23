package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary

interface TripPlannerRepository {
    /** The TTC planner's itineraries from [from] to [to], leaving no earlier than [departAtMillis]. */
    suspend fun plan(from: Coordinates, to: Coordinates, departAtMillis: Long): Result<List<Itinerary>>
}
