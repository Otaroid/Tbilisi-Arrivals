package otaroid.arrivals.widget.di

import android.content.Context

/**
 * Process-wide handle on the [AppContainer].
 *
 * [init] is called from `ArrivalsApp.onCreate` and defensively from every widget, worker,
 * and activity entry point, because a widget update can wake the process without going
 * through the launcher. It is idempotent and safe to call from any thread.
 */
object Graph {

    @Volatile
    private var container: AppContainer? = null

    val current: AppContainer
        get() = checkNotNull(container) { "Graph.init(context) was never called" }

    fun init(context: Context) {
        if (container != null) return
        synchronized(this) {
            if (container == null) {
                container = DefaultAppContainer(context.applicationContext)
            }
        }
    }
}
