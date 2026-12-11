package otaroid.arrivals.widget.data.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.toDomain
import otaroid.arrivals.widget.domain.decodePolyline
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.RoutePattern
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition
import otaroid.arrivals.widget.domain.repository.BusTrackerRepository

private const val BUS_MODE = "BUS"

/**
 * A route's stops and road do not change while the app is open, so each (stop, route) is built
 * once per process — four kinds of request — and only positions are fetched on every poll.
 * Failures are not cached: the next poll tries again.
 */
class DefaultBusTrackerRepository(private val api: TtcApi) : BusTrackerRepository {
    private val routes = HashMap<String, TrackedRoute?>()
    private val lock = Mutex()

    override suspend fun route(stopId: String, routeName: String): Result<TrackedRoute?> = safeCall {
        val key = "$stopId|$routeName"
        lock.withLock {
            if (key in routes) return@withLock routes[key]
            build(stopId, routeName).also { routes[key] = it }
        }
    }

    override suspend fun positions(route: TrackedRoute): Result<List<VehiclePosition>> = safeCall {
        api.positions(route.routeId, route.patterns.map { it.suffix }).flatMap { (suffix, buses) ->
            buses.map { VehiclePosition(it.vehicleId, Coordinates(it.lat, it.lon), it.nextStopId, suffix) }
        }
    }

    private suspend fun build(stopId: String, routeName: String): TrackedRoute? {
        // A metro line can share a bus's number; the board only lists buses, so a bus wins.
        val match = api.stopRoutes(stopId).filter { it.shortName == routeName }
            .sortedByDescending { it.mode == BUS_MODE }
            .firstOrNull() ?: return null
        val detail = api.route(match.id)
        val patterns = detail.patterns.mapNotNull { pattern ->
            val stops = api.patternStops(match.id, pattern.patternSuffix).map { it.toDomain() }
            if (stops.none { it.id == stopId }) null else pattern.patternSuffix to stops
        }
        if (patterns.isEmpty()) return null
        val paths = api.polylines(match.id, patterns.map { it.first })
        return TrackedRoute(
            routeId = match.id,
            shortName = routeName,
            patterns = patterns.map { (suffix, stops) ->
                RoutePattern(suffix, stops, paths[suffix]?.encodedValue?.let(::decodePolyline).orEmpty())
            },
        )
    }
}
