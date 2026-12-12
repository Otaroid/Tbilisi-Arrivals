package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Coordinates

/** Walking time over real streets. A failure is any reason there is no route to use. */
interface WalkRouterRepository {
    suspend fun walkSeconds(from: Coordinates, to: Coordinates): Result<Int>
}
