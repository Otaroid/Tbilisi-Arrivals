package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.domain.LEAVE_MARGIN_SECONDS
import otaroid.arrivals.widget.domain.TripPlan
import otaroid.arrivals.widget.domain.bestPlan
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.model.boardingLeg
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.TripPlannerRepository
import otaroid.arrivals.widget.domain.routeAt
import otaroid.arrivals.widget.domain.walkKey
import otaroid.arrivals.widget.domain.walkSeconds

/** The planner names a stop by its point only; one this close is the same stop. */
private const val SAME_STOP_METERS = 60.0

/** A trip's best plan, with the ends it runs between and the stop it boards at. */
data class PlannedTrip(
    val from: Place,
    val to: Place,
    val plan: TripPlan,
    /** The network's id for the boarding stop, when the planner's point matched one. */
    val boardingStopId: String?,
    /** The walk is the rider's own timing rather than the planner's estimate. */
    val walkIsTimed: Boolean,
)

/**
 * Asks the TTC planner for the trip and picks the itinerary to take. The planner's own walk
 * to the first stop is replaced by the rider's timed one wherever there is one — that is the
 * whole point of timing it. The margin is the route's own too, once enough of its buses have
 * been seen arriving.
 */
class PlanTripUseCase(
    private val placesRepository: PlacesRepository,
    private val stopsRepository: StopsRepository,
    private val planner: TripPlannerRepository,
    private val accuracy: AccuracyRepository,
) {
    /** Failure = the planner could not be reached; success(null) = nothing left to catch. */
    suspend operator fun invoke(trip: Trip, nowMillis: Long): Result<PlannedTrip?> {
        val places = placesRepository.places.first()
        val from = places.firstOrNull { it.id == trip.fromPlaceId } ?: return Result.success(null)
        val to = places.firstOrNull { it.id == trip.toPlaceId } ?: return Result.success(null)
        val itineraries = planner.plan(from.coordinates, to.coordinates, nowMillis).getOrElse {
            return Result.failure(it)
        }
        val stops = stopsRepository.stops().getOrNull().orEmpty()
        val timings = placesRepository.walkTimings.first()
        val stopFor = { itinerary: Itinerary ->
            itinerary.boardingLeg?.let { leg -> stops.nearestTo(leg.from) }
        }
        val records = accuracy.records.first()
        val marginFor = { itinerary: Itinerary ->
            val ride = itinerary.boardingLeg?.takeIf { it.isRealtime }
            val stop = stopFor(itinerary)
            val route = ride?.routeName
            if (route == null || stop == null) LEAVE_MARGIN_SECONDS
            else records.routeAt(stop.id, route)?.marginSeconds ?: LEAVE_MARGIN_SECONDS
        }
        val plan = itineraries.bestPlan(nowMillis, marginFor) { itinerary ->
            stopFor(itinerary)?.let { stop ->
                timings[walkKey(from.id, stop.id)]?.takeIf { it.isNotEmpty() }?.let { walkSeconds(it, 0) }
            }
        } ?: return Result.success(null)
        val boardingStopId = stopFor(plan.itinerary)?.id
        val timed = boardingStopId?.let { timings[walkKey(from.id, it)] }.orEmpty().isNotEmpty()
        return Result.success(PlannedTrip(from, to, plan, boardingStopId, timed))
    }

    private fun List<Stop>.nearestTo(point: Coordinates): Stop? =
        map { it to it.coordinates.distanceTo(point) }
            .filter { it.second <= SAME_STOP_METERS }
            .minByOrNull { it.second }
            ?.first
}
