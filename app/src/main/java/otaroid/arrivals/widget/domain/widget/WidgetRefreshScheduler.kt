package otaroid.arrivals.widget.domain.widget

/**
 * Lets the domain ask for a widget refresh without knowing about WorkManager.
 * Implemented in the widget layer.
 */
interface WidgetRefreshScheduler {
    fun refreshNow()

    fun schedulePeriodic()

    fun cancelPeriodic()
}
