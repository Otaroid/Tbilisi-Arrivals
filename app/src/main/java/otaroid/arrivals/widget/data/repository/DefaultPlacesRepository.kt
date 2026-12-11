package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.DayOfWeek
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.data.local.arrivalsJson
import otaroid.arrivals.widget.data.local.arrivalsPreferences
import otaroid.arrivals.widget.data.local.decodeOrNull
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.plusWalk
import otaroid.arrivals.widget.domain.repository.Departure
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.RoutedWalk
import otaroid.arrivals.widget.domain.walkKey

private val PLACES_KEY = stringPreferencesKey("places")
private val WALKS_KEY = stringPreferencesKey("walkTimings")
private val ROUTED_KEY = stringPreferencesKey("routedWalks")
private val TRIPS_KEY = stringPreferencesKey("trips")
private val DEPARTURE_KEY = stringPreferencesKey("departure")
private val WATCHED_KEY = stringPreferencesKey("watchedStops")

/** Fences cost a slot each and Android allows 100, so the watched list stays short. */
private const val MAX_WATCHED_STOPS = 20

@Serializable
private data class PlaceEntity(val id: String, val name: String, val lat: Double, val lon: Double)

/** Days by name, not ordinal, like every other stored value. */
@Serializable
private data class TripEntity(
    val id: String,
    val from: String,
    val to: String,
    val days: List<String>,
    val start: Int,
    val end: Int,
)

@Serializable
private data class RoutedWalkEntity(val seconds: Int, val lat: Double, val lon: Double)

@Serializable
private data class DepartureEntity(val placeId: String, val at: Long)

class DefaultPlacesRepository(context: Context) : PlacesRepository {
    private val preferences = context.arrivalsPreferences

    // The store re-emits on every favorite and snapshot write, so only real changes go out.
    private fun <T> read(transform: (Preferences) -> T): Flow<T> =
        preferences.data.map(transform).distinctUntilChanged()

    override val places: Flow<List<Place>> = read { it.places() }
        .map { stored -> stored.map { Place(it.id, it.name, Coordinates(it.lat, it.lon)) } }

    override val walkTimings: Flow<Map<String, List<Int>>> = read { it.walks() }

    override val routedWalks: Flow<Map<String, RoutedWalk>> = read { it.routed() }
        .map { stored -> stored.mapValues { (_, e) -> RoutedWalk(e.seconds, Coordinates(e.lat, e.lon)) } }

    override val trips: Flow<List<Trip>> = read { it.trips() }.map { stored ->
        stored.map { entity ->
            Trip(
                id = entity.id,
                fromPlaceId = entity.from,
                toPlaceId = entity.to,
                days = entity.days.mapNotNull { day -> DayOfWeek.entries.firstOrNull { it.name == day } }.toSet(),
                startMinute = entity.start,
                endMinute = entity.end,
            )
        }
    }

    override val departure: Flow<Departure?> = read {
        decodeOrNull<DepartureEntity>(it[DEPARTURE_KEY])?.let { d -> Departure(d.placeId, d.at) }
    }

    override val watchedStopIds: Flow<Set<String>> = read { it.watched().toSet() }

    override suspend fun add(place: Place) {
        preferences.edit {
            val entity = place.run { PlaceEntity(id, name, coordinates.latitude, coordinates.longitude) }
            it.write(PLACES_KEY, it.places() + entity)
        }
    }

    override suspend fun remove(placeId: String) {
        preferences.edit {
            it.write(PLACES_KEY, it.places().filterNot { place -> place.id == placeId })
            it.write(WALKS_KEY, it.walks().filterKeys { key -> !key.startsWith("$placeId|") })
            it.write(ROUTED_KEY, it.routed().filterKeys { key -> !key.startsWith("$placeId|") })
            it.write(TRIPS_KEY, it.trips().filterNot { trip -> trip.from == placeId || trip.to == placeId })
        }
    }

    override suspend fun recordWalk(placeId: String, stopId: String, seconds: Int) {
        preferences.edit {
            val walks = it.walks()
            val key = walkKey(placeId, stopId)
            it.write(WALKS_KEY, walks + (key to walks[key].orEmpty().plusWalk(seconds)))
        }
    }

    override suspend fun saveRoutedWalk(placeId: String, stopId: String, walk: RoutedWalk) {
        preferences.edit {
            val entity = RoutedWalkEntity(walk.seconds, walk.stop.latitude, walk.stop.longitude)
            it.write(ROUTED_KEY, it.routed() + (walkKey(placeId, stopId) to entity))
        }
    }

    override suspend fun addTrip(trip: Trip) {
        preferences.edit {
            val entity = trip.run {
                TripEntity(id, fromPlaceId, toPlaceId, days.sorted().map { d -> d.name }, startMinute, endMinute)
            }
            it.write(TRIPS_KEY, it.trips() + entity)
        }
    }

    override suspend fun removeTrip(tripId: String) {
        preferences.edit { it.write(TRIPS_KEY, it.trips().filterNot { trip -> trip.id == tripId }) }
    }

    override suspend fun setDeparture(departure: Departure?) {
        preferences.edit {
            if (departure == null) {
                it.remove(DEPARTURE_KEY)
            } else {
                it.write(DEPARTURE_KEY, DepartureEntity(departure.placeId, departure.atMillis))
            }
        }
    }

    override suspend fun watchStop(stopId: String) {
        preferences.edit {
            val watched = it.watched()
            if (stopId !in watched) it.write(WATCHED_KEY, (watched + stopId).takeLast(MAX_WATCHED_STOPS))
        }
    }

    private fun Preferences.places(): List<PlaceEntity> = decodeOrNull<List<PlaceEntity>>(this[PLACES_KEY]).orEmpty()

    private fun Preferences.walks(): Map<String, List<Int>> =
        decodeOrNull<Map<String, List<Int>>>(this[WALKS_KEY]).orEmpty()

    private fun Preferences.routed(): Map<String, RoutedWalkEntity> =
        decodeOrNull<Map<String, RoutedWalkEntity>>(this[ROUTED_KEY]).orEmpty()

    private fun Preferences.trips(): List<TripEntity> = decodeOrNull<List<TripEntity>>(this[TRIPS_KEY]).orEmpty()

    private fun Preferences.watched(): List<String> = decodeOrNull<List<String>>(this[WATCHED_KEY]).orEmpty()

    private inline fun <reified T> MutablePreferences.write(key: Preferences.Key<String>, value: T) {
        this[key] = arrivalsJson.encodeToString(value)
    }
}
