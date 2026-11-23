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

/**
 * How long the walk to a stop is. [place] is set when the rider stands at a saved place and
 * the stop is a trip from it — the only case where a stopwatch reading may be filed.
 */
data class Walk(
    val seconds: Int,
    val place: Place?,
    val isLearned: Boolean,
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
            ?: return Walk(estimatedWalkSeconds(fix, stop.coordinates), place = null, isLearned = false)
        val timings = placesRepository.walkTimings.first()[walkKey(place.id, stopId)].orEmpty()
        return Walk(
            seconds = walkSeconds(timings, estimatedWalkSeconds(place.coordinates, stop.coordinates)),
            place = place,
            isLearned = timings.isNotEmpty(),
        )
    }
}
