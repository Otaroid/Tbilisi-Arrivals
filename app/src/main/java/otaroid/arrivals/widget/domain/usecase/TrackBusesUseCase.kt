package otaroid.arrivals.widget.domain.usecase

import otaroid.arrivals.widget.domain.MAX_TRACKED_BUSES
import otaroid.arrivals.widget.domain.approachingBuses
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.TrackedRoute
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
 * [stopId], and the gateway's own minutes for them when those can be matched.
 */
class TrackBusesUseCase(
    private val tracker: BusTrackerRepository,
    private val arrivals: ArrivalsRepository,
) {
    suspend operator fun invoke(stopId: String, routeName: String): TrackResult {
        val route = tracker.route(stopId, routeName).getOrElse { return TrackResult.Offline }
            ?: return TrackResult.UnknownRoute
        val positions = tracker.positions(route).getOrElse { return TrackResult.Offline }
        // A failed arrivals fetch only costs the minutes; the distances still stand.
        val waits = arrivals.arrivals(stopId, forceRefresh = true).getOrNull().orEmpty()
            .filter { it.routeName == routeName && it.isRealtime }
            .mapNotNull { it.waitMinutes }
            .sorted()
        val approaching = approachingBuses(route, positions, stopId, limit = Int.MAX_VALUE)
        return when {
            positions.isEmpty() && waits.isNotEmpty() -> TrackResult.NoLivePosition(route)
            approaching.isEmpty() -> TrackResult.NoBusApproaching(route)
            else -> TrackResult.Buses(
                route,
                approaching.take(MAX_TRACKED_BUSES).withWaits(waits, approachingCount = approaching.size),
            )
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
