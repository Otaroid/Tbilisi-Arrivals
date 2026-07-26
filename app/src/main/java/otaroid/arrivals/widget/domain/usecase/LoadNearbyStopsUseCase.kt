package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository

data class NearbyStops(
    val stops: List<NearbyStop>,
    /** True when the device fix was unusable and the city center was used instead. */
    val usingFallbackOrigin: Boolean,
)

/** Resolves an origin (device fix, else city center) and lists the closest stops to it. */
class LoadNearbyStopsUseCase(
    private val locationRepository: LocationRepository,
    private val stopsRepository: StopsRepository,
) {
    suspend operator fun invoke(limit: Int = DEFAULT_LIMIT): Result<NearbyStops> = coroutineScope {
        // The stop list is needed whatever the origin turns out to be, so it is loaded
        // while the fix settles — on a cold start that overlaps two slow calls instead of
        // queueing them. `nearby` then reads the list the warm-up cached.
        val warmup = async { stopsRepository.stops() }
        val fix = locationRepository.currentCoordinates()
        warmup.await()
        stopsRepository.nearby(origin = fix ?: Coordinates.TBILISI_CENTER, limit = limit)
            .map { NearbyStops(stops = it, usingFallbackOrigin = fix == null) }
    }

    companion object {
        const val DEFAULT_LIMIT = 20
    }
}
