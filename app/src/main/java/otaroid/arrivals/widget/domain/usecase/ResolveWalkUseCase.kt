package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.domain.TRIP_REACH_METERS
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.estimatedWalkSeconds
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.placeAt
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.walkKey
import otaroid.arrivals.widget.domain.walkSeconds

/** Where a walk's time came from, best first. Its name is the label shown beside it. */
enum class WalkSource {
    /** The median of the rider's own timed walks — always preferred when there is one. */
    TIMED,

    /** OSM's foot router over real streets. */
    ROUTED,

    /** Straight line stretched for streets. */
    EST,
}

/**
 * How long the walk to a stop is. [place] is set when the rider stands at a saved place and
 * the stop is a trip from it — the only case where a stopwatch reading may be filed.
 */
data class Walk(
    val seconds: Int,
    val place: Place?,
    val source: WalkSource,
)

class ResolveWalkUseCase(
    private val placesRepository: PlacesRepository,
    private val stopsRepository: StopsRepository,
) {
    /** Null without a fix, or for a stop the stop list no longer carries. */
    suspend operator fun invoke(fix: Coordinates?, stopId: String): Walk? {
        fix ?: return null
        val stop = stopsRepository.stops().getOrNull()?.firstOrNull { it.id == stopId } ?: return null
        val place = placesRepository.places.first().placeAt(fix)
            ?.takeIf { it.coordinates.distanceTo(stop.coordinates) <= TRIP_REACH_METERS }
            ?: return Walk(estimatedWalkSeconds(fix, stop.coordinates), place = null, WalkSource.EST)
        val key = walkKey(place.id, stopId)
        val timings = placesRepository.walkTimings.first()[key].orEmpty()
        if (timings.isNotEmpty()) return Walk(walkSeconds(timings, estimate = 0), place, WalkSource.TIMED)
        // A route for where the stop used to stand is no longer this walk; estimate until rerouted.
        val routed = placesRepository.routedWalks.first()[key]?.takeIf { it.stop == stop.coordinates }
        if (routed != null) return Walk(routed.seconds, place, WalkSource.ROUTED)
        return Walk(estimatedWalkSeconds(place.coordinates, stop.coordinates), place, WalkSource.EST)
    }
}
