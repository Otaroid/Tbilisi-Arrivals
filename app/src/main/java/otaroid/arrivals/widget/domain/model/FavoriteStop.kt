package otaroid.arrivals.widget.domain.model

/**
 * A starred stop. Carries no coordinates: favorites outlive any single stop list
 * fetch, so distances are resolved against [Stop] data when needed.
 */
data class FavoriteStop(
    val id: String,
    val code: String?,
    val name: String,
)

fun Stop.toFavorite(): FavoriteStop = FavoriteStop(id = id, code = code, name = name)
