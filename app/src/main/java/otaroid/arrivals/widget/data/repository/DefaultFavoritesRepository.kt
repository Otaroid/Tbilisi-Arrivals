package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import otaroid.arrivals.widget.data.local.decodeOrNull
import otaroid.arrivals.widget.data.local.entity.FavoriteStopEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.data.local.arrivalsJson
import otaroid.arrivals.widget.data.local.arrivalsPreferences
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.repository.FavoritesRepository

private val FAVORITES_KEY = stringPreferencesKey("favorites")

class DefaultFavoritesRepository(context: Context) : FavoritesRepository {
    private val preferences = context.arrivalsPreferences

    override val favorites: Flow<List<FavoriteStop>> = preferences.data.map { stored ->
        read(stored[FAVORITES_KEY]).map(FavoriteStopEntity::toDomain)
    }

    override suspend fun toggle(stop: FavoriteStop) {
        preferences.edit { it.write(it.toggled(stop.toEntity())) }
    }

    override suspend fun rename(stopId: String, customName: String?) {
        preferences.edit { it.write(it.renamed(stopId, customName)) }
    }

    private fun MutablePreferences.renamed(
        stopId: String,
        customName: String?,
    ): List<FavoriteStopEntity> = read(this[FAVORITES_KEY]).map {
        if (it.id == stopId) it.copy(customName = customName) else it
    }

    private fun MutablePreferences.toggled(stop: FavoriteStopEntity): List<FavoriteStopEntity> {
        val current = read(this[FAVORITES_KEY])
        val alreadyStarred = current.any { it.id == stop.id }
        return if (alreadyStarred) current.filterNot { it.id == stop.id } else current + stop
    }

    private fun MutablePreferences.write(favorites: List<FavoriteStopEntity>) {
        this[FAVORITES_KEY] = arrivalsJson.encodeToString(favorites)
    }

    private fun read(raw: String?): List<FavoriteStopEntity> =
        decodeOrNull<List<FavoriteStopEntity>>(raw).orEmpty()
}
