package otaroid.arrivals.widget.domain.usecase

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
    suspend operator fun invoke(limit: Int = DEFAULT_LIMIT): Result<NearbyStops> {
        val fix = locationRepository.currentCoordinates()
        val origin = fix ?: Coordinates.TBILISI_CENTER
        return stopsRepository.nearby(origin, limit)
            .map { NearbyStops(stops = it, usingFallbackOrigin = fix == null) }
    }

    companion object {
        const val DEFAULT_LIMIT = 20
    }
}
