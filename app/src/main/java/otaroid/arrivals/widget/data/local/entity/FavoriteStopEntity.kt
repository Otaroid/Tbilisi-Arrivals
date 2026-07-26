package otaroid.arrivals.widget.data.local.entity

import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.FavoriteStop

@Serializable
data class FavoriteStopEntity(
    val id: String,
    val code: String? = null,
    val name: String,
    /** Absent in payloads written before route filtering, i.e. "show every route". */
    val routes: List<String> = emptyList(),
    /** Absent in payloads written before renaming, i.e. "use the official name". */
    val customName: String? = null,
)

fun FavoriteStopEntity.toDomain(): FavoriteStop = FavoriteStop(
    id = id,
    code = code,
    name = name,
    routeFilter = routes.toSet(),
    customName = customName,
)

fun FavoriteStop.toEntity(): FavoriteStopEntity = FavoriteStopEntity(
    id = id,
    code = code,
    name = name,
    routes = routeFilter.toList(),
    customName = customName,
)
