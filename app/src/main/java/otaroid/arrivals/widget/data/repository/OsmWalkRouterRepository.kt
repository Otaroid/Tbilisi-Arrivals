package otaroid.arrivals.widget.data.repository

import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.remote.OsmApi
import otaroid.arrivals.widget.data.remote.dto.walkSeconds
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.repository.WalkRouterRepository

class OsmWalkRouterRepository(private val api: OsmApi) : WalkRouterRepository {
    override suspend fun walkSeconds(from: Coordinates, to: Coordinates): Result<Int> = safeCall {
        api.walkRoute(from, to).walkSeconds() ?: error("OSRM found no walking route")
    }
}
