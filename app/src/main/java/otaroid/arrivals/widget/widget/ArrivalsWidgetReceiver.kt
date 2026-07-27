package otaroid.arrivals.widget.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.AppContainer
import otaroid.arrivals.widget.di.Graph

class ArrivalsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ArrivalsWidget()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        container(context).widgetRefreshScheduler.refreshNow()
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val container = container(context)
        // The rider's interval only comes back from DataStore asynchronously, while a
        // receiver callback cannot wait. The one-shot refresh enqueued below keeps the
        // process up for the read, and a later interval change reschedules anyway.
        container.applicationScope.launch {
            val settings = container.settingsRepository.settings.first()
            container.widgetRefreshScheduler.schedulePeriodic(settings.refreshInterval)
        }
        container.widgetRefreshScheduler.refreshNow()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        container(context).widgetRefreshScheduler.cancelPeriodic()
    }

    private fun container(context: Context): AppContainer {
        Graph.init(context)
        return Graph.current
    }
}
