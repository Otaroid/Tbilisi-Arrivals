package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.forRoutes
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository

/** One stop to load, plus the routes worth showing for it (empty = every route). */
data class ArrivalsTarget(
    val stopId: String,
    val routeFilter: Set<String> = emptySet(),
)

data class StopArrivals(
    val stopId: String,
    val arrivals: ArrivalsState,
)

fun FavoriteStop.toArrivalsTarget(): ArrivalsTarget = ArrivalsTarget(id, routeFilter)

/**
 * Fans out one arrivals request per stop and streams each board as it lands, so a slow
 * stop never holds up the rest. Every stop is asked for at once; the repository caps how
 * many actually reach the gateway and serves the stops it already has.
 */
class LoadArrivalsUseCase(
    private val arrivalsRepository: ArrivalsRepository,
) {
    operator fun invoke(
        targets: List<ArrivalsTarget>,
        maxPerStop: Int = NO_LIMIT,
        forceRefresh: Boolean = false,
    ): Flow<StopArrivals> = channelFlow {
        targets.forEach { target ->
            launch { send(load(target, maxPerStop, forceRefresh)) }
        }
    }

    private suspend fun load(
        target: ArrivalsTarget,
        maxPerStop: Int,
        forceRefresh: Boolean,
    ): StopArrivals = StopArrivals(
        stopId = target.stopId,
        arrivals = arrivalsRepository.arrivals(target.stopId, forceRefresh)
            .toArrivalsState(target.routeFilter, maxPerStop),
    )

    /** Filtering comes before the cap, so a filtered board still fills up. */
    private fun Result<List<Arrival>>.toArrivalsState(
        routeFilter: Set<String>,
        maxPerStop: Int,
    ): ArrivalsState = fold(
        onSuccess = { ArrivalsState.Ready(it.forRoutes(routeFilter).take(maxPerStop)) },
        onFailure = { ArrivalsState.Unavailable },
    )

    companion object {
        const val NO_LIMIT = Int.MAX_VALUE
    }
}
