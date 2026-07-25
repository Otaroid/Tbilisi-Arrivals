package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.FavoriteStop

interface FavoritesRepository {
    val favorites: Flow<List<FavoriteStop>>

    /** Stars [stop] if absent, unstars it if already present. */
    suspend fun toggle(stop: FavoriteStop)
}
