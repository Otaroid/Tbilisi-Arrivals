package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository

data class MapStops(
    /** The whole network. The map picks a screenful out of it as the rider moves. */
    val stops: List<Stop>,
    /** Where the map opens. */
    val origin: Coordinates,
    /** True when the device fix was unusable and the city center was used instead. */
    val usingFallbackOrigin: Boolean,
)

/**
 * The map's one load: every stop in the network, plus somewhere to open on.
 *
 * Unlike [LoadNearbyStopsUseCase] this does not narrow the list — panning is not a reload,
 * so the map holds the whole thing and filters it by viewport in memory. The fix is only the
 * opening camera; a rider who denies location gets the city center and a map that still works.
 */
class LoadMapStopsUseCase(
    private val locationRepository: LocationRepository,
    private val stopsRepository: StopsRepository,
) {
    suspend operator fun invoke(): Result<MapStops> = coroutineScope {
        // Same overlap as the nearby board: the list is wanted whatever the fix turns out
        // to be, so it downloads while the fix settles instead of after it.
        val stops = async { stopsRepository.stops() }
        val fix = locationRepository.currentCoordinates()
        stops.await().map {
            MapStops(
                stops = it,
                origin = fix ?: Coordinates.TBILISI_CENTER,
                usingFallbackOrigin = fix == null,
            )
        }
    }
}
