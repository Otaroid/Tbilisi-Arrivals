package otaroid.arrivals.widget.data.repository

import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.toDomain
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.SoonestFirst
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository

class DefaultArrivalsRepository(private val api: TtcApi) : ArrivalsRepository {
    override suspend fun arrivals(stopId: String): Result<List<Arrival>> = safeCall {
        api.arrivals(stopId).map(ArrivalDto::toDomain).sortedWith(SoonestFirst)
    }
}
