package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import otaroid.arrivals.widget.domain.widget.WidgetUpdater

class GlanceWidgetUpdater(private val context: Context) : WidgetUpdater {
    override suspend fun updateAll() = ArrivalsWidget().updateAll(context)
}
