package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository

data class StopArrivals(
    val stopId: String,
    val arrivals: ArrivalsState,
)

/**
 * Fans out one arrivals request per stop and streams each board as it lands, so a slow
 * stop never holds up the rest. Concurrency is capped to stay polite to the gateway.
 */
class LoadArrivalsUseCase(
    private val arrivalsRepository: ArrivalsRepository,
) {
    operator fun invoke(stopIds: List<String>, maxPerStop: Int = NO_LIMIT): Flow<StopArrivals> =
        channelFlow {
            val gate = Semaphore(MAX_PARALLEL_REQUESTS)
            stopIds.forEach { stopId ->
                launch { gate.withPermit { send(load(stopId, maxPerStop)) } }
            }
        }

    private suspend fun load(stopId: String, maxPerStop: Int): StopArrivals =
        StopArrivals(stopId, arrivalsRepository.arrivals(stopId).toArrivalsState(maxPerStop))

    private fun Result<List<Arrival>>.toArrivalsState(maxPerStop: Int): ArrivalsState = fold(
        onSuccess = { ArrivalsState.Ready(it.take(maxPerStop)) },
        onFailure = { ArrivalsState.Unavailable },
    )

    companion object {
        const val NO_LIMIT = Int.MAX_VALUE
        private const val MAX_PARALLEL_REQUESTS = 6
    }
}
