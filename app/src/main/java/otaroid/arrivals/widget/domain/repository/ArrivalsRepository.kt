package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Arrival

interface ArrivalsRepository {
    /**
     * Upcoming arrivals for one stop, soonest first. A board fetched seconds ago is
     * replayed; [forceRefresh] (a manual refresh) always goes to the gateway.
     */
    suspend fun arrivals(stopId: String, forceRefresh: Boolean = false): Result<List<Arrival>>
}
