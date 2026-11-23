package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.data.local.arrivalsJson
import otaroid.arrivals.widget.data.local.arrivalsPreferences
import otaroid.arrivals.widget.data.local.decodeOrNull
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.plusWalk
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.walkKey

private val PLACES_KEY = stringPreferencesKey("places")
private val WALKS_KEY = stringPreferencesKey("walkTimings")

@Serializable
private data class PlaceEntity(val id: String, val name: String, val lat: Double, val lon: Double)

class DefaultPlacesRepository(context: Context) : PlacesRepository {
    private val preferences = context.arrivalsPreferences

    // The store re-emits on every favorite and snapshot write, so only real changes go out.
    override val places: Flow<List<Place>> = preferences.data
        .map { readPlaces(it[PLACES_KEY]) }
        .distinctUntilChanged()
        .map { stored -> stored.map { Place(it.id, it.name, Coordinates(it.lat, it.lon)) } }

    override val walkTimings: Flow<Map<String, List<Int>>> = preferences.data
        .map { readWalks(it[WALKS_KEY]) }
        .distinctUntilChanged()

    override suspend fun add(place: Place) {
        preferences.edit {
            val entity = place.run { PlaceEntity(id, name, coordinates.latitude, coordinates.longitude) }
            it[PLACES_KEY] = arrivalsJson.encodeToString(readPlaces(it[PLACES_KEY]) + entity)
        }
    }

    override suspend fun remove(placeId: String) {
        preferences.edit {
            val places = readPlaces(it[PLACES_KEY]).filterNot { place -> place.id == placeId }
            val walks = readWalks(it[WALKS_KEY]).filterKeys { key -> !key.startsWith("$placeId|") }
            it[PLACES_KEY] = arrivalsJson.encodeToString(places)
            it[WALKS_KEY] = arrivalsJson.encodeToString(walks)
        }
    }

    override suspend fun recordWalk(placeId: String, stopId: String, seconds: Int) {
        preferences.edit {
            val walks = readWalks(it[WALKS_KEY])
            val key = walkKey(placeId, stopId)
            val updated = walks + (key to walks[key].orEmpty().plusWalk(seconds))
            it[WALKS_KEY] = arrivalsJson.encodeToString(updated)
        }
    }

    private fun readPlaces(raw: String?): List<PlaceEntity> =
        decodeOrNull<List<PlaceEntity>>(raw).orEmpty()

    private fun readWalks(raw: String?): Map<String, List<Int>> =
        decodeOrNull<Map<String, List<Int>>>(raw).orEmpty()
}
