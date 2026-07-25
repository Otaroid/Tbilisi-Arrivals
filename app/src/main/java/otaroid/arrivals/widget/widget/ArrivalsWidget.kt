package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.widget.ui.BoardContent

/**
 * Renders the latest published snapshot and nothing else — the widget never fetches.
 * See [WidgetRefreshWorker] for the write side.
 */
class ArrivalsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val snapshots = Graph.current.snapshotRepository.snapshot
        provideContent {
            val snapshot by snapshots.collectAsState(initial = null)
            BoardContent(snapshot)
        }
    }
}
