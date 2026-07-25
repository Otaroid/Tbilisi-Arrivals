package otaroid.arrivals.widget.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler

class ArrivalsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ArrivalsWidget()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduler(context).refreshNow()
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduler(context).schedulePeriodic()
        scheduler(context).refreshNow()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        scheduler(context).cancelPeriodic()
    }

    private fun scheduler(context: Context): WidgetRefreshScheduler {
        Graph.init(context)
        return Graph.current.widgetRefreshScheduler
    }
}
