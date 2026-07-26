package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.FavoriteStop

interface FavoritesRepository {
    val favorites: Flow<List<FavoriteStop>>

    /** Stars [stop] if absent, unstars it if already present. */
    suspend fun toggle(stop: FavoriteStop)

    /**
     * Relabels the favorite with [stopId]; a null [customName] restores the official name.
     * A stop that is no longer starred is left alone.
     */
    suspend fun rename(stopId: String, customName: String?)
}
