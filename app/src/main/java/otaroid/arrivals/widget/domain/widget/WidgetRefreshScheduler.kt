package otaroid.arrivals.widget.domain.widget

import otaroid.arrivals.widget.domain.model.RefreshInterval

/**
 * Lets the domain ask for a widget refresh without knowing about WorkManager.
 * Implemented in the widget layer.
 */
interface WidgetRefreshScheduler {
    fun refreshNow()

    /** Starts the periodic refresh, or re-times a running one, at [interval]. */
    fun schedulePeriodic(interval: RefreshInterval)

    /**
     * Re-times the periodic refresh the way [schedulePeriodic] does, but only while a widget
     * is actually placed — changing the interval must not start waking the device for a
     * home screen that has no board on it.
     */
    suspend fun reschedulePeriodic(interval: RefreshInterval)

    fun cancelPeriodic()
}
