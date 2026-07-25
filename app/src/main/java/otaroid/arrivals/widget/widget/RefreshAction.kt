package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import otaroid.arrivals.widget.di.Graph

/** Backs the widget's manual refresh tap. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        Graph.init(context)
        Graph.current.widgetRefreshScheduler.refreshNow()
    }
}
