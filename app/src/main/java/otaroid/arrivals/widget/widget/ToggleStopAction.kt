package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import otaroid.arrivals.widget.di.Graph

/** Backs the widget's stop toggle: on to the next favorite it holds, without a fetch. */
class ToggleStopAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        Graph.init(context)
        Graph.current.advanceWidgetStop()
    }
}
