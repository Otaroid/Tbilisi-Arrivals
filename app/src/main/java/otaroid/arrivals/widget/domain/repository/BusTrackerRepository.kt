package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition

/**
 * Route structure and live buses. Polled by the tracker screen, a running `GO` and a trip's window —
 * each of them something the rider can see running. Never by the widget or its worker.
 */
interface BusTrackerRepository {
    /** The route named [routeName] at [stopId], with only its directions that call there; null when none does. */
    suspend fun route(stopId: String, routeName: String): Result<TrackedRoute?>

    suspend fun positions(route: TrackedRoute): Result<List<VehiclePosition>>
}
