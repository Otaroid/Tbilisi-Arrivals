package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.domain.TRIP_REACH_METERS
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.RoutedWalk
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.WalkRouterRepository
import otaroid.arrivals.widget.domain.walkKey

/**
 * Routes, over OSM streets, every (place, favorite) walk that is a trip and has no route yet —
 * or whose stop has moved since it was routed. Each pair is asked once, one at a time, which is
 * what the community router's usage policy asks for. A failed pair stays unrouted and is tried
 * again on the next call; its walk reads as an estimate meanwhile. Never throws (bar
 * cancellation): it runs on the app scope, where an escaped error would crash the process.
 *
 * Runs from the app's own scope when places or favorites change — never from the widget worker,
 * alarms or the leave session, which only read what this stored.
 */
class RefreshRoutedWalksUseCase(
    private val placesRepository: PlacesRepository,
    private val favoritesRepository: FavoritesRepository,
    private val stopsRepository: StopsRepository,
    private val router: WalkRouterRepository,
) {
    suspend operator fun invoke() {
        safeCall { refresh() }
    }

    private suspend fun refresh() {
        val places = placesRepository.places.first()
        if (places.isEmpty()) return
        val favoriteIds = favoritesRepository.favorites.first().mapTo(HashSet()) { it.id }
        val stops = stopsRepository.stops().getOrNull().orEmpty().filter { it.id in favoriteIds }
        val routed = placesRepository.routedWalks.first()
        for (place in places) {
            for (stop in stops) {
                if (place.coordinates.distanceTo(stop.coordinates) > TRIP_REACH_METERS) continue
                // shortcut: exact coordinate equality, upgrade to a distance threshold if the stop list jitters
                if (routed[walkKey(place.id, stop.id)]?.stop == stop.coordinates) continue
                router.walkSeconds(place.coordinates, stop.coordinates).onSuccess { seconds ->
                    placesRepository.saveRoutedWalk(place.id, stop.id, RoutedWalk(seconds, stop.coordinates))
                }
            }
        }
    }
}
