package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Arrival

interface ArrivalsRepository {
    /** Upcoming arrivals for one stop, soonest first. Always live — never cached. */
    suspend fun arrivals(stopId: String): Result<List<Arrival>>
}
