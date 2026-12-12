package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition

/** Route structure and live buses for the tracker. Never called from the widget, worker, alarms or session. */
interface BusTrackerRepository {
    /** The route named [routeName] at [stopId], with only its directions that call there; null when none does. */
    suspend fun route(stopId: String, routeName: String): Result<TrackedRoute?>

    suspend fun positions(route: TrackedRoute): Result<List<VehiclePosition>>
}
