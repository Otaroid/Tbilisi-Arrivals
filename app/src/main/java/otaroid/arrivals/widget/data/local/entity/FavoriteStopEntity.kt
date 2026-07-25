package otaroid.arrivals.widget.data.local.entity

import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.FavoriteStop

@Serializable
data class FavoriteStopEntity(
    val id: String,
    val code: String? = null,
    val name: String,
)

fun FavoriteStopEntity.toDomain(): FavoriteStop = FavoriteStop(id = id, code = code, name = name)

fun FavoriteStop.toEntity(): FavoriteStopEntity =
    FavoriteStopEntity(id = id, code = code, name = name)
