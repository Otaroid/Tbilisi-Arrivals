package otaroid.arrivals.widget.domain.model

/**
 * A starred stop. Carries no coordinates: favorites outlive any single stop list
 * fetch, so distances are resolved against [Stop] data when needed.
 */
data class FavoriteStop(
    val id: String,
    val code: String?,
    val name: String,
    /**
     * Routes this favorite shows, picked when the stop was starred. Empty means every
     * route calling at the stop — see [forRoutes].
     */
    val routeFilter: Set<String> = emptySet(),
    /**
     * The rider's own label for this stop ("HOME", "WORK"). Null keeps the official
     * [name], so a stop renamed upstream still follows along.
     */
    val customName: String? = null,
) {
    /** What every board — app and widget alike — prints for this stop. */
    val displayName: String get() = customName ?: name
}

fun Stop.toFavorite(routeFilter: Set<String> = emptySet()): FavoriteStop =
    FavoriteStop(id = id, code = code, name = name, routeFilter = routeFilter)

/** Blank input clears the label back to the official name rather than storing an empty one. */
fun String?.toCustomName(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
