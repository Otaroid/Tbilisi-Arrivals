package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Which of the snapshot's stops the widget is showing. Shared by every widget instance, like
 * the favorites they are drawn from — there is no per-widget configuration.
 */
interface WidgetSelectionRepository {
    /** Null until the rider has toggled: the widget then draws the first board. */
    val selectedStopId: Flow<String?>

    suspend fun select(stopId: String)
}
