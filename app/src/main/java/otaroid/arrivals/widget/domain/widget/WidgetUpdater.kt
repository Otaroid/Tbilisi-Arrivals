package otaroid.arrivals.widget.domain.widget

/**
 * Redraws the placed widgets from the snapshot already stored — no network, no worker.
 * Enough for a change that is purely how the board looks. Implemented in the widget layer.
 */
fun interface WidgetUpdater {
    suspend fun updateAll()
}
