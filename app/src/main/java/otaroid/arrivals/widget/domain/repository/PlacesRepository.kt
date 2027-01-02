package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.Trip

/**
 * A walk the geofences saw start: the rider left [placeId] at [atMillis] and is heading somewhere.
 * [isClosed] once they reached a stop — the walk is filed, but that they left still counts.
 */
data class Departure(val placeId: String, val atMillis: Long, val isClosed: Boolean = false)

/**
 * A walk OSM's foot router timed over real streets. [stop] is where the stop stood when it was
 * routed, so a stop the network later moves is routed again rather than served stale.
 */
data class RoutedWalk(val seconds: Int, val stop: Coordinates)

/** Places, the trips between them, and everything learned about walking from them. */
interface PlacesRepository {
    val places: Flow<List<Place>>

    /** Timed walks in seconds, oldest first, keyed by [otaroid.arrivals.widget.domain.walkKey]. */
    val walkTimings: Flow<Map<String, List<Int>>>

    /** OSM-routed walks, keyed like [walkTimings]. Read by anything; written only off the worker. */
    val routedWalks: Flow<Map<String, RoutedWalk>>

    val trips: Flow<List<Trip>>

    /** The last time the rider was seen leaving a place. */
    val departure: Flow<Departure?>

    /** Stops a trip plan boarded at, so their fences can time the walk there too. */
    val watchedStopIds: Flow<Set<String>>

    suspend fun add(place: Place)

    /** Drops the place, its trips, and every walk timed from it. */
    suspend fun remove(placeId: String)

    suspend fun recordWalk(placeId: String, stopId: String, seconds: Int)

    suspend fun saveRoutedWalk(placeId: String, stopId: String, walk: RoutedWalk)

    suspend fun addTrip(trip: Trip)

    suspend fun removeTrip(tripId: String)

    suspend fun setDeparture(departure: Departure)

    suspend fun watchStop(stopId: String)
}
