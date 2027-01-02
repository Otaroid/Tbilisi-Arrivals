package otaroid.arrivals.widget.domain.usecase

import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.domain.MAX_TRACKED_BUSES
import otaroid.arrivals.widget.domain.approachingBuses
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.SoonestFirst
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.passedVehicles
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.BusTrackerRepository

sealed interface TrackResult {
    data class Buses(val route: TrackedRoute, val buses: List<ApproachingBus>) : TrackResult

    /** Positions came back, but every bus has passed the stop or is going the other way. */
    data class NoBusApproaching(val route: TrackedRoute) : TrackResult

    /** The gateway expects buses (realtime arrivals) but reports none of them on the road. */
    data class NoLivePosition(val route: TrackedRoute) : TrackResult

    /** The stop has no route by that name — it is not one the tracker can follow. */
    data object UnknownRoute : TrackResult

    data object Offline : TrackResult
}

/**
 * One poll of the tracker: where the route's buses are, which of them are still coming to
 * [stopId], the gateway's own minutes for them when those can be matched, and minutes by their
 * position once there is a pace to work them out from. Every poll also feeds [observer], which
 * is how the app learns how good those times are.
 */
class TrackBusesUseCase(
    private val tracker: BusTrackerRepository,
    private val arrivals: ArrivalsRepository,
    private val observer: BusObserver,
    private val timeProvider: TimeProvider,
) {
    /** [fetched] is the stop's board when the caller has only just loaded it, to save a request. */
    suspend operator fun invoke(
        stopId: String,
        routeName: String,
        fetched: List<Arrival>? = null,
    ): TrackResult {
        val route = tracker.route(stopId, routeName).getOrElse { return TrackResult.Offline }
            ?: return TrackResult.UnknownRoute
        val positions = tracker.positions(route).getOrElse { return TrackResult.Offline }
        // A failed arrivals fetch only costs the minutes; the distances still stand.
        val board = fetched ?: arrivals.arrivals(stopId, forceRefresh = true).getOrNull()
        val waits = board.orEmpty()
            .filter { it.routeName == routeName && it.isRealtime }
            .mapNotNull { it.waitMinutes }
            .sorted()
        val onTheWay = approachingBuses(route, positions, stopId, limit = Int.MAX_VALUE)
        val paired = onTheWay.withWaits(waits, approachingCount = onTheWay.size)
        // An empty feed is only believed when the board agrees there is no bus. Otherwise it is
        // an outage, and taking it at its word would write off every bus on the road.
        val approaching = if (positions.isNotEmpty() || (board != null && waits.isEmpty())) {
            observer.observe(
                stopId = stopId,
                stopName = route.stopName(stopId),
                routeName = routeName,
                approaching = paired,
                passed = passedVehicles(route, positions, stopId),
                atMillis = timeProvider.nowMillis(),
            )
        } else {
            paired
        }
        return when {
            positions.isEmpty() && waits.isNotEmpty() -> TrackResult.NoLivePosition(route)
            approaching.isEmpty() -> TrackResult.NoBusApproaching(route)
            else -> TrackResult.Buses(route, approaching.take(MAX_TRACKED_BUSES))
        }
    }

    private fun TrackedRoute.stopName(stopId: String): String =
        patterns.firstNotNullOfOrNull { pattern -> pattern.stops.firstOrNull { it.id == stopId } }?.name ?: stopId
}

/**
 * The stop's board with each followed bus's position-based minutes beside the gateway's own.
 * [buses] come from a poll of this same board, nearest first, so its times line up by order; a
 * bus that was not matched to a time leaves that arrival as the gateway sent it.
 */
fun List<Arrival>.withPositions(routeName: String, buses: List<ApproachingBus>): List<Arrival> {
    var index = 0
    return sortedWith(SoonestFirst).map { arrival ->
        if (arrival.routeName != routeName || !arrival.isRealtime || arrival.waitMinutes == null) {
            arrival
        } else {
            val bus = buses.getOrNull(index++)?.takeIf { it.waitMinutes == arrival.waitMinutes }
            arrival.copy(positionMinutes = bus?.positionMinutes)
        }
    }
}

/**
 * Lends the gateway's realtime minutes to the buses by order — the nearest bus gets the soonest
 * time. Arrivals carry no vehicle id, so the order is all that ties the two together, and it
 * only holds when both sides count the same buses; otherwise no bus gets a time rather than the
 * wrong one.
 */
fun List<ApproachingBus>.withWaits(realtimeWaits: List<Int>, approachingCount: Int): List<ApproachingBus> =
    if (realtimeWaits.size != approachingCount) this
    else mapIndexed { index, bus -> bus.copy(waitMinutes = realtimeWaits[index]) }
