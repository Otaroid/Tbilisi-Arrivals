package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.widget.ui.BoardContent
import otaroid.arrivals.widget.widget.ui.widgetBoardStyles

/**
 * Renders the latest published snapshot and nothing else — the widget never fetches.
 * See [WidgetRefreshWorker] for the write side.
 */
class ArrivalsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val container = Graph.current
        val snapshots = container.snapshotRepository.snapshot
        val themes = container.settingsRepository.settings.map { it.boardTheme }
        // Read once up front so the first frame is already in the rider's colours instead
        // of repainting from the default a moment later.
        val currentTheme = themes.first()
        provideContent {
            val snapshot by snapshots.collectAsState(initial = null)
            val theme by themes.collectAsState(initial = currentTheme)
            BoardContent(snapshot, remember(theme) { widgetBoardStyles(theme, context) })
        }
    }
}
